package com.fittingroom.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.regex.Pattern;

final class Photos {
    private static final Pattern PHOTO_NAME = Pattern.compile("[a-f0-9-]+\\.jpg");
    private final Context context;
    private final File directory;
    private final Garments garments;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(20 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getAllocationByteCount(); }
    };

    Photos(Context context, Garments garments) {
        this.garments = garments;
        this.context = context.getApplicationContext();
        directory = new File(context.getFilesDir(), "photos");
    }

    Bitmap bitmap(String asset, String file) {
        Garments.Template template = garments.templateForAsset(asset);
        String key = file.isEmpty() ? asset : file;
        if (key.isEmpty()) return null;
        Bitmap cached = cache.get(key);
        if (cached != null) return cached;
        Bitmap loaded = null;
        if (!file.isEmpty()) {
            if (!PHOTO_NAME.matcher(file).matches()) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 2;
            loaded = BitmapFactory.decodeFile(new File(directory, file).getPath(), options);
        }
        if (loaded == null && template != null) {
            loaded = GarmentArt.render(template.type, template.color);
        } else if (loaded == null && !asset.isEmpty()) {
            try (InputStream stream = context.getAssets().open("pieces/" + asset + ".webp")) {
                Bitmap original = BitmapFactory.decodeStream(stream);
                if (original != null) loaded = original.hasAlpha() ? original : sampleLayer(original);
            } catch (IOException ignored) {}
        }
        if (loaded != null) cache.put(key, loaded);
        return loaded;
    }

    private static Bitmap sampleLayer(Bitmap original) {
        int width = original.getWidth(), height = original.getHeight();
        int[] pixels = new int[width * height];
        original.getPixels(pixels, 0, width, 0, 0, width, height);
        // The sample art is flattened on white. Restore an alpha layer before animating opacity.
        for (int i = 0; i < pixels.length; i++) {
            int red = (pixels[i] >>> 16) & 255, green = (pixels[i] >>> 8) & 255, blue = pixels[i] & 255;
            int white = Math.min(red, Math.min(green, blue));
            int alpha = 255 - white;
            if (alpha == 0) pixels[i] = 0;
            else pixels[i] = (alpha << 24) | (((red - white) * 255 / alpha) << 16)
                | (((green - white) * 255 / alpha) << 8) | ((blue - white) * 255 / alpha);
        }
        Bitmap layer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        layer.setPixels(pixels, 0, width, 0, 0, width, height);
        return layer;
    }

    void delete(String file) {
        if (!PHOTO_NAME.matcher(file).matches()) return;
        cache.remove(file);
        new File(directory, file).delete();
    }

    byte[] bytes(String file) throws IOException {
        if (!PHOTO_NAME.matcher(file).matches()) throw new IOException("Invalid photo");
        return Files.readAllBytes(new File(directory, file).toPath());
    }

    byte[] analysisBytes(String file) throws IOException {
        byte[] jpeg = bytes(file);
        if (jpeg.length <= 450_000) return jpeg;
        Bitmap bitmap = bitmap("", file);
        ByteArrayOutputStream reduced = new ByteArrayOutputStream();
        if (bitmap == null || !bitmap.compress(Bitmap.CompressFormat.JPEG, 82, reduced) || reduced.size() > 450_000)
            throw new IOException("Could not prepare photo");
        return reduced.toByteArray();
    }

    String read(Uri uri, boolean camera) throws IOException {
        ImageDecoder.Source source = camera ? ImageDecoder.createSource(CaptureProvider.file(context))
            : ImageDecoder.createSource(context.getContentResolver(), uri);
        Bitmap bitmap = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            int width = info.getSize().getWidth(), height = info.getSize().getHeight();
            float scale = Math.min(1f, 1050f / Math.max(width, height));
            decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        return write(bitmap);
    }

    String crop(String file, PhotoCrop.Bounds bounds) throws IOException {
        if (bounds == PhotoCrop.Bounds.FULL) return file;
        if (!PHOTO_NAME.matcher(file).matches()) throw new IOException("Invalid photo");
        Bitmap source = BitmapFactory.decodeFile(new File(directory, file).getPath());
        if (source == null) throw new IOException("Could not open photo");
        int left = bounds.left * source.getWidth() / 1000;
        int top = bounds.top * source.getHeight() / 1000;
        int right = Math.max(left + 1, bounds.right * source.getWidth() / 1000);
        int bottom = Math.max(top + 1, bounds.bottom * source.getHeight() / 1000);
        return write(Bitmap.createBitmap(source, left, top, right - left, bottom - top));
    }

    private String write(Bitmap bitmap) throws IOException {
        String file = Wardrobe.id() + ".jpg";
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Photo storage unavailable");
        try (FileOutputStream target = new FileOutputStream(new File(directory, file))) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, target)) throw new IOException("Could not encode photo");
        } catch (IOException e) {
            delete(file);
            throw e;
        }
        return file;
    }
}
