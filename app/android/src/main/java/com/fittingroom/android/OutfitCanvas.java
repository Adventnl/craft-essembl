package com.fittingroom.android;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

final class OutfitCanvas extends FrameLayout {
    private final Ui ui;
    private final Photos photos;
    private final Function<String, Wardrobe.Piece> resolve;
    private final boolean editable;
    private final Map<String, Tile> tiles = new HashMap<>();
    private final Wave wave;
    private final TextView empty;
    private List<Wardrobe.Slot> slots = new ArrayList<>();
    private String selected = "";
    private int layoutWidth, layoutHeight;
    private final Consumer<String> onSelect;
    private final Consumer<Wardrobe.Slot> onMove;

    OutfitCanvas(Ui ui, Photos photos, Function<String, Wardrobe.Piece> resolve, boolean editable,
                 Consumer<String> onSelect, Consumer<Wardrobe.Slot> onMove) {
        super(ui.context);
        this.ui = ui;
        this.photos = photos;
        this.resolve = resolve;
        this.editable = editable;
        this.onSelect = onSelect;
        this.onMove = onMove;
        setBackground(ui.shape(ui.canvas, 17, ui.line));
        setClipToOutline(true);
        setMotionEventSplittingEnabled(false);
        empty = ui.text("Add pieces to start your outfit.", 14, 510, 0xff585f51);
        empty.setGravity(Gravity.CENTER);
        addView(empty, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        wave = new Wave();
        addView(wave, new FrameLayout.LayoutParams(-1, -1));
        if (!editable) setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        else setOnClickListener(view -> onSelect.accept(""));
    }

    void show(List<Wardrobe.Slot> next, String selection, boolean flowing) {
        Set<String> ids = new HashSet<>();
        for (Wardrobe.Slot slot : next) ids.add(slot.id);
        for (String previous : new HashSet<>(tiles.keySet())) if (!ids.contains(previous)) {
            Tile tile = tiles.remove(previous);
            tile.setClickable(false);
            tile.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            tile.animate().cancel();
            if (flowing && Motion.enabled() && isLaidOut()) {
                tile.animate().alpha(0).scaleX(.72f).scaleY(.72f).translationYBy(ui.dp(14))
                    .setStartDelay(0).setDuration(190).setInterpolator(Motion.EXIT)
                    .withEndAction(() -> removeView(tile)).start();
            } else removeView(tile);
        }
        slots = new ArrayList<>(next);
        selected = selection;
        empty.setVisibility(editable && slots.isEmpty() ? VISIBLE : GONE);
        int index = 0;
        for (Wardrobe.Slot slot : next) {
            Wardrobe.Piece piece = resolve.apply(slot.id);
            if (piece == null) continue;
            Tile tile = tiles.get(slot.id);
            boolean fresh = tile == null;
            if (fresh) {
                tile = new Tile(piece);
                tiles.put(slot.id, tile);
                addView(tile, new FrameLayout.LayoutParams(1, 1));
            }
            tile.target = slot;
            tile.mark(slot.id.equals(selected));
            tile.bringToFront();
            if (getWidth() > 0) position(tile, slot, flowing, fresh, index);
            else tile.animateOnLayout = flowing;
            index++;
        }
        wave.bringToFront();
        if (flowing && !next.isEmpty()) wave.sweep();
    }

    void select(String id) {
        selected = id;
        for (Tile tile : tiles.values()) tile.mark(tile.piece.id.equals(id));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        boolean resized = layoutWidth != r - l || layoutHeight != b - t;
        layoutWidth = r - l;
        layoutHeight = b - t;
        int index = 0;
        for (Wardrobe.Slot slot : slots) {
            Tile tile = tiles.get(slot.id);
            if (tile == null) continue;
            if (resized || tile.drawn == null) {
                position(tile, slot, tile.animateOnLayout, true, index);
                tile.animateOnLayout = false;
            } else place(tile, tile.drawn);
            index++;
        }
    }

    private void position(Tile tile, Wardrobe.Slot to, boolean animated, boolean fresh, int index) {
        if (tile.move != null) tile.move.cancel();
        Wardrobe.Slot from = tile.drawn;
        if (!animated || !Motion.enabled() || (!fresh && equal(from, to))) {
            place(tile, to);
            return;
        }
        if (fresh || from == null) {
            place(tile, to);
            Motion.enter(tile, ui.dp(-18 + (index % 3) * 16), ui.dp(23), .84f, 520, Math.min(index, 5) * 41L);
            return;
        }
        float curve = Wardrobe.limit((to.x - from.x) * .24f, -7, 7);
        tile.move = ValueAnimator.ofFloat(0, 1);
        tile.move.setInterpolator(Motion.CURRENT);
        tile.move.setDuration(485);
        tile.move.setStartDelay(Math.min(index, 5) * 28L);
        tile.move.addUpdateListener(value -> {
            float t = (float) value.getAnimatedValue();
            float bend = (float) Math.sin(Math.PI * t) * curve;
            place(tile, new Wardrobe.Slot(to.id, lerp(from.x, to.x, t), lerp(from.y, to.y, t) + bend,
                lerp(from.w, to.w, t), lerp(from.h, to.h, t)));
        });
        tile.move.start();
    }

    private void place(Tile tile, Wardrobe.Slot rect) {
        tile.drawn = rect;
        int width = Math.max(1, Math.round(getWidth() * rect.w / 100));
        int height = Math.max(1, Math.round(getHeight() * rect.h / 100));
        int left = Math.round(getWidth() * (rect.x - rect.w / 2) / 100);
        int top = Math.round(getHeight() * (rect.y - rect.h / 2) / 100);
        if (tile.getMeasuredWidth() != width || tile.getMeasuredHeight() != height) {
            tile.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        tile.layout(left, top, left + width, top + height);
    }

    private static float lerp(float start, float end, float progress) { return start + (end - start) * progress; }
    private static boolean equal(Wardrobe.Slot a, Wardrobe.Slot b) {
        return a != null && a.x == b.x && a.y == b.y && a.w == b.w && a.h == b.h;
    }

    private final class Tile extends FrameLayout {
        final Wardrobe.Piece piece;
        Wardrobe.Slot target, drawn, anchor, original;
        boolean animateOnLayout;
        ValueAnimator move;
        float originX, originY, span;
        boolean dragging, pinched, tapped;

        Tile(Wardrobe.Piece piece) {
            super(ui.context);
            this.piece = piece;
            Bitmap bitmap = photos.bitmap(piece.asset, piece.photo);
            View picture;
            if (bitmap == null) picture = new Glyph(ui.context, "hanger", ui.muted, 30);
            else {
                ImageView image = new ImageView(ui.context);
                image.setImageBitmap(bitmap);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                picture = image;
            }
            picture.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(picture, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            setPadding(ui.dp(3),ui.dp(3),ui.dp(3),ui.dp(3));
            if (editable) {
                ui.activate(this, piece.name, Color.TRANSPARENT, 10, Color.TRANSPARENT,
                    () -> onSelect.accept(piece.id.equals(selected) ? "" : piece.id));
                setOnTouchListener(this::handle);
            }
        }

        void mark(boolean active) {
            setSelected(active);
            setBackground(ui.shape(active ? ui.tint : Color.TRANSPARENT, 10, active ? ui.olive : Color.TRANSPARENT));
        }

        private boolean handle(View view, MotionEvent originalEvent) {
            MotionEvent event = originalEvent;
            int action = event.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    if (move != null) move.cancel();
                    animate().cancel();
                    setAlpha(1);
                    setTranslationX(0);
                    setTranslationY(0);
                    setScaleX(1);
                    setScaleY(1);
                    original = target;
                    anchor = drawn == null ? target : drawn;
                    originX = event.getRawX();
                    originY = event.getRawY();
                    dragging = false;
                    pinched = false;
                    tapped = piece.id.equals(selected);
                    setPressed(true);
                    getParent().requestDisallowInterceptTouchEvent(true);
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (event.getPointerCount() != 2) break;
                    startGesture();
                    pinched = true;
                    anchor = drawn;
                    originX = (event.getRawX(0) + event.getRawX(1)) / 2;
                    originY = (event.getRawY(0) + event.getRawY(1)) / 2;
                    span = distance(event);
                    break;
                case MotionEvent.ACTION_MOVE:
                    boolean two = pinched && event.getPointerCount() > 1;
                    float x = two ? (event.getRawX(0) + event.getRawX(1)) / 2 : event.getRawX();
                    float y = two ? (event.getRawY(0) + event.getRawY(1)) / 2 : event.getRawY();
                    if (!dragging && Math.hypot(x - originX, y - originY) > ViewConfiguration.get(ui.context).getScaledTouchSlop())
                        startGesture();
                    if (dragging) {
                        float cx = anchor.x + (x - originX) * 100 / OutfitCanvas.this.getWidth();
                        float cy = anchor.y + (y - originY) * 100 / OutfitCanvas.this.getHeight();
                        place(this, two ? anchor.scale(distance(event) / Math.max(span, 1), cx, cy) : anchor.move(cx, cy));
                    }
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                    if (event.getPointerCount() == 2) {
                        int remaining = event.getActionIndex() == 0 ? 1 : 0;
                        pinched = false;
                        anchor = drawn;
                        originX = event.getRawX(remaining);
                        originY = event.getRawY(remaining);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    setPressed(false);
                    if (dragging) {
                        setElevation(0);
                        onMove.accept(drawn);
                        Motion.pop(this);
                    } else if (tapped == piece.id.equals(selected)) performClick();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    setPressed(false);
                    setElevation(0);
                    position(this, original, true, false, 0);
                    break;
                default: break;
            }
            return true;
        }

        private void startGesture() {
            setPressed(false);
            dragging = true;
            onSelect.accept(piece.id);
            setElevation(ui.dp(6));
        }

        private float distance(MotionEvent event) {
            return (float) Math.hypot(event.getRawX(0) - event.getRawX(1), event.getRawY(0) - event.getRawY(1));
        }
    }

    private final class Wave extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Matrix shaderPosition = new Matrix();
        private LinearGradient gradient;
        private float position;
        private ValueAnimator animator;

        Wave() {
            super(ui.context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void sweep() {
            if (!Motion.enabled()) return;
            if (animator != null) animator.cancel();
            setVisibility(VISIBLE);
            animator = ValueAnimator.ofFloat(-.65f, 1.45f);
            animator.setDuration(720);
            animator.setInterpolator(Motion.CURRENT);
            animator.addUpdateListener(frame -> { position = (float) frame.getAnimatedValue(); invalidate(); });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator finished) { setVisibility(INVISIBLE); }
            });
            animator.start();
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            if (w == 0) return;
            gradient = new LinearGradient(-.18f*w, 0, .32f*w, 0, new int[]{0x00EBFAD4, 0x70FEFFEC, 0x00EBFAD4},
                new float[]{0,.47f,1}, Shader.TileMode.CLAMP);
            paint.setShader(gradient);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (animator == null || !animator.isRunning() || gradient == null) return;
            float w = getWidth(), h = getHeight(), x = position * w;
            shaderPosition.setTranslate(x, 0);
            gradient.setLocalMatrix(shaderPosition);
            path.reset();
            path.moveTo(x-.2f*w, 0);
            path.cubicTo(x+.13f*w, h*.27f, x-.34f*w, h*.56f, x-.07f*w, h);
            path.lineTo(x+.28f*w, h);
            path.cubicTo(x+.03f*w, h*.62f, x+.47f*w, h*.35f, x+.11f*w, 0);
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
