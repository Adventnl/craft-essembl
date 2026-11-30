package com.fittingroom.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class Glyph extends View {
    private final String name;
    private final int size;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    Glyph(Context context, String name, int color, int size) {
        super(context);
        this.name = name;
        this.size = Math.round(size * getResources().getDisplayMetrics().density);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.65f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void tint(int color) { paint.setColor(color); invalidate(); }

    @Override protected void onMeasure(int w, int h) { setMeasuredDimension(resolveSize(size, w), resolveSize(size, h)); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float side = Math.min(size, Math.min(getWidth(), getHeight()));
        canvas.save();
        canvas.translate((getWidth() - side) / 2, (getHeight() - side) / 2);
        canvas.scale(side / 24, side / 24);
        draw(canvas, name, paint);
        canvas.restore();
    }

    private static void draw(Canvas c, String name, Paint p) {
        Path path = new Path();
        switch (name) {
            case "today":
                lines(c,p,3,10,12,3,21,10,21,20,15,20,15,14,9,14,9,20,3,20,3,10); break;
            case "hanger":
                path.moveTo(9.7f,7.4f); path.cubicTo(9.7f,3,16,3,15,7.7f); path.cubicTo(14.8f,9,12,9.8f,12,11);
                path.lineTo(3,16.8f); path.quadTo(1.5f,18.8f,4,19.4f); path.lineTo(20,19.4f);
                path.quadTo(22.5f,18.8f,21,16.8f); path.lineTo(12,11); c.drawPath(path,p); break;
            case "studio":
                c.drawRoundRect(3,5,21,19,3,3,p);
                lines(c,p,8,9,16,9); lines(c,p,8,15,16,15); lines(c,p,10,7,10,11); lines(c,p,14,13,14,17); break;
            case "shop":
                c.drawRoundRect(4,8,20,21,2.5f,2.5f,p); c.drawArc(8,3,16,14,180,180,false,p); break;
            case "profile":
                c.drawCircle(12,12,9,p); c.drawCircle(12,9.3f,2.75f,p); c.drawArc(6.5f,13.4f,17.5f,22,191,157,false,p); break;
            case "plus": lines(c,p,12,5,12,19); lines(c,p,5,12,19,12); break;
            case "minus": lines(c,p,5,12,19,12); break;
            case "check": lines(c,p,4,12,9.4f,17.2f,20,6.8f); break;
            case "close": lines(c,p,6,6,18,18); lines(c,p,6,18,18,6); break;
            case "next": lines(c,p,9,5,16,12,9,19); break;
            case "back": lines(c,p,15,5,8,12,15,19); break;
            case "arrow": lines(c,p,4,12,20,12,14,6); lines(c,p,20,12,14,18); break;
            case "heart": case "heartFill":
                path.moveTo(12,20.7f); path.cubicTo(10,19.3f,3,15,3,9.5f); path.cubicTo(3,4,9.5f,3.2f,12,8);
                path.cubicTo(14.5f,3.2f,21,4,21,9.5f); path.cubicTo(21,15,14,19.3f,12,20.7f);
                if (name.equals("heartFill")) p.setStyle(Paint.Style.FILL);
                c.drawPath(path,p); p.setStyle(Paint.Style.STROKE); break;
            case "camera":
                lines(c,p,3,8,7,8,9,5,15,5,17,8,21,8,21,19,3,19,3,8); c.drawCircle(12,13.3f,3.25f,p); break;
            case "photo":
                c.drawRoundRect(3,4,21,20,3,3,p); c.drawCircle(8.5f,9,1.5f,p); lines(c,p,4,17,10,12,14,15,18,10,21,13); break;
            case "search": c.drawCircle(10.4f,10.4f,5.7f,p); lines(c,p,14.7f,14.7f,20,20); break;
            case "spark":
                path.moveTo(10,2); path.quadTo(11,9,17,11); path.quadTo(11,13,10,20); path.quadTo(9,13,3,11);
                path.quadTo(9,9,10,2); c.drawPath(path,p); lines(c,p,19,3,19,8); lines(c,p,16.5f,5.5f,21.5f,5.5f);
                lines(c,p,19,15,19,21); lines(c,p,16,18,22,18); break;
            case "undo": case "redo":
                if (name.equals("redo")) { c.translate(24,0); c.scale(-1,1); }
                lines(c,p,8,5,3,10,8,15); path.moveTo(3,10); path.lineTo(14,10);
                path.cubicTo(21,10,23,19,15,19); c.drawPath(path,p); break;
            case "swap":
                lines(c,p,3,8,20,8,16,4); lines(c,p,21,16,4,16,8,20); break;
            case "grid":
                c.drawRoundRect(3,3,10,10,1.4f,1.4f,p); c.drawRoundRect(14,3,21,10,1.4f,1.4f,p);
                c.drawRoundRect(3,14,10,21,1.4f,1.4f,p); c.drawRoundRect(14,14,21,21,1.4f,1.4f,p); break;
            case "layers":
                lines(c,p,3,9,12,4,21,9,12,14,3,9); lines(c,p,3,13,12,18,21,13); lines(c,p,3,17,12,22,21,17); break;
            case "down": lines(c,p,5,9,12,16,19,9); break;
            case "up": lines(c,p,5,15,12,8,19,15); break;
            case "sun":
                c.drawCircle(12,12,4,p); lines(c,p,12,2,12,5); lines(c,p,12,19,12,22); lines(c,p,2,12,5,12);
                lines(c,p,19,12,22,12); lines(c,p,5,5,7,7); lines(c,p,17,17,19,19);
                lines(c,p,5,19,7,17); lines(c,p,17,7,19,5); break;
            case "filter":
                lines(c,p,4,6,20,6); lines(c,p,7,12,17,12); lines(c,p,10,18,14,18); break;
            case "trash":
                lines(c,p,4,6,20,6); lines(c,p,9,6,9,3,15,3,15,6); lines(c,p,6,6,7,21,17,21,18,6);
                lines(c,p,10,10,10,17); lines(c,p,14,10,14,17); break;
            default: throw new IllegalArgumentException("Unknown icon " + name);
        }
    }

    private static void lines(Canvas canvas, Paint paint, float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        canvas.drawPath(path, paint);
    }
}
