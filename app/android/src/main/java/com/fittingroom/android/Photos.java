package com.fittingroom.android;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.LruCache;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

final class Photos {
    static final class Imported {
        final String file, name, category, color;

        Imported(String file, String name, String category, String color) {
            this.file = file;
            this.name = name;
            this.category = category;
            this.color = color;
        }
    }

    private final Context context;
    private final File directory;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(20 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getAllocationByteCount(); }
    };

    Photos(Context context) {
        this.context = context.getApplicationContext();
        directory = new File(context.getFilesDir(), "photos");
    }

    Bitmap bitmap(String asset, String file) {
        String key = file.isEmpty() ? asset : file;
        if (key.isEmpty()) return null;
        Bitmap cached = cache.get(key);
        if (cached != null) return cached;
        Bitmap loaded = null;
        if (!file.isEmpty()) {
            if (!file.matches("[a-f0-9-]+\\.jpg")) return null;
            loaded = BitmapFactory.decodeFile(new File(directory, file).getPath());
        } else {
            try (InputStream stream = context.getAssets().open("pieces/" + asset + ".webp")) {
                Bitmap original = BitmapFactory.decodeStream(stream);
                if (original != null) loaded = sampleLayer(original);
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
        if (!file.matches("[a-f0-9-]+\\.jpg")) return;
        cache.remove(file);
        new File(directory, file).delete();
    }

    Imported read(Uri uri, boolean camera) throws IOException {
        String original = camera ? "" : displayName(uri);
        ImageDecoder.Source source = camera ? ImageDecoder.createSource(CaptureProvider.file(context))
            : ImageDecoder.createSource(context.getContentResolver(), uri);
        Bitmap bitmap = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            int width = info.getSize().getWidth(), height = info.getSize().getHeight();
            float scale = Math.min(1f, 1050f / Math.max(width, height));
            decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        String color = dominantColor(bitmap);
        String file = Wardrobe.id() + ".jpg";
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Photo storage unavailable");
        try (FileOutputStream target = new FileOutputStream(new File(directory, file))) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, target)) throw new IOException("Could not encode photo");
        } catch (IOException e) {
            delete(file);
            throw e;
        }
        cache.put(file, bitmap);
        String name = Wardrobe.clean(original.replaceFirst("\\.[^.]+$", "").replaceAll("[_-]+", " "), 60);
        if (name.matches("(?i)(img|image|photo|dsc|pxl|screenshot|camera|file|capture)?\\s*[0-9 ]*")) name = "";
        return new Imported(file, name, category(original), color);
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            return cursor != null && cursor.moveToFirst() && !cursor.isNull(0) ? cursor.getString(0) : "";
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String category(String name) {
        String test = name.toLowerCase(Locale.ROOT);
        String[] patterns = {".*(shirt|sweater|blouse|knit|pullover|tee).*", ".*(jeans|pants|trouser|shorts|skirt|chino).*",
            ".*(jacket|coat|blazer|cardigan|hoodie).*", ".*(sneaker|shoe|loafer|boot|trainer|sandal).*",
            ".*(hat|beanie|cap).*", ".*(bag|belt|watch|scarf|jewel|sunglass).*"};
        for (int i = 0; i < patterns.length; i++) if (test.matches(patterns[i])) return Wardrobe.CATEGORIES.get(i);
        return "";
    }

    private static String dominantColor(Bitmap bitmap) {
        int[][] palette = {{226,219,199},{41,40,43},{63,91,143},{96,106,64},{119,70,50},{174,144,113},{126,61,84},{126,126,128}};
        int[] votes = new int[palette.length];
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        for (int y = 0; y < 20; y++) for (int x = 0; x < 20; x++) {
            int pixel = bitmap.getPixel(Math.min(w - 1, (int) (w * (.28f + .022f * x))),
                Math.min(h - 1, (int) (h * (.28f + .022f * y))));
            int r = (pixel >> 16) & 255, g = (pixel >> 8) & 255, b = pixel & 255;
            if ((pixel >>> 24) < 180 || Math.min(r, Math.min(g, b)) > 246) continue;
            int nearest = 0, min = Integer.MAX_VALUE;
            for (int i = 0; i < palette.length; i++) {
                int dr = r - palette[i][0], dg = g - palette[i][1], db = b - palette[i][2];
                int distance = dr * dr + dg * dg + db * db;
                if (distance < min) { nearest = i; min = distance; }
            }
            votes[nearest]++;
        }
        int result = 0;
        for (int i = 1; i < votes.length; i++) if (votes[i] > votes[result]) result = i;
        return Wardrobe.COLORS.get(result);
    }
}
