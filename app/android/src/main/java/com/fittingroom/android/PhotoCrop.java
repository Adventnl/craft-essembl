package com.fittingroom.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import org.json.JSONException;
import org.json.JSONObject;

final class PhotoCrop extends View {
    static final class Bounds {
        static final Bounds FULL = new Bounds(0, 0, 1000, 1000);
        final int left, top, right, bottom;

        private Bounds(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        static Bounds read(int[] values) {
            if (values == null || values.length != 4) return FULL;
            int left = values[0], top = values[1], right = values[2], bottom = values[3];
            if (left < 0 || top < 0 || right > 1000 || bottom > 1000
                || right < 100 || bottom < 100 || right - left < 100 || bottom - top < 100)
                return FULL;
            return left == 0 && top == 0 && right == 1000 && bottom == 1000 ? FULL : new Bounds(left, top, right, bottom);
        }

        static Bounds read(JSONObject values) {
            if (values == null) return FULL;
            return read(new int[] {values.optInt("left", -1), values.optInt("top", -1),
                values.optInt("right", -1), values.optInt("bottom", -1)});
        }

        int[] array() { return new int[] {left, top, right, bottom}; }

        JSONObject json() throws JSONException {
            return new JSONObject().put("left", left).put("top", top).put("right", right).put("bottom", bottom);
        }
    }

    private final Bitmap bitmap;
    private final int[] trim;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF();
    private final RectF selection = new RectF();

    PhotoCrop(Context context, Bitmap bitmap, Bounds bounds) {
        super(context);
        this.bitmap = bitmap;
        trim = new int[] {bounds.left, bounds.top, 1000 - bounds.right, 1000 - bounds.bottom};
        setContentDescription("Crop preview");
    }

    Bounds bounds() {
        return Bounds.read(new int[] {trim[0], trim[1], 1000 - trim[2], 1000 - trim[3]});
    }

    void addControls(LinearLayout content, Ui ui) {
        String[] labels = {"Trim left", "Trim top", "Trim right", "Trim bottom"};
        for (int i = 0; i < labels.length; i++) {
            final int edge = i;
            SeekBar slider = new SeekBar(getContext());
            slider.setMax(900);
            slider.setProgress(trim[edge]);
            slider.setContentDescription(labels[edge]);
            content.addView(ui.text(labels[edge], 13, 600, ui.ink));
            content.addView(slider, ui.match());
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                    trim[edge] = Math.min(value, 900 - trim[(edge + 2) % 4]);
                    if (value != trim[edge]) bar.setProgress(trim[edge]);
                    invalidate();
                }

                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min((float) getWidth() / bitmap.getWidth(), (float) getHeight() / bitmap.getHeight());
        float width = bitmap.getWidth() * scale, height = bitmap.getHeight() * scale;
        float x = (getWidth() - width) / 2, y = (getHeight() - height) / 2;
        image.set(x, y, x + width, y + height);
        canvas.drawBitmap(bitmap, null, image, paint);
        selection.set(x + width * trim[0] / 1000, y + height * trim[1] / 1000,
            x + width * (1000 - trim[2]) / 1000, y + height * (1000 - trim[3]) / 1000);
        canvas.save();
        canvas.clipRect(image);
        canvas.clipOutRect(selection);
        canvas.drawColor(0x88000000);
        canvas.restore();
        paint.setColor(0xffffffff);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(getResources().getDisplayMetrics().density * 2);
        canvas.drawRect(selection, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
