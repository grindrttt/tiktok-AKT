package akt.studio.tiktok;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

final class AktIcon extends Drawable {
    enum Shape { NOW, COLLECTION, PLUS, GLYPH, SETTINGS, PLAY, STAR, CHECK, LINK, BACK }

    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Shape shape;
    private final int size;

    AktIcon(Shape shape, int color, int size) {
        this.shape = shape;
        this.size = size;
        pen.setColor(color);
        pen.setStrokeWidth(1.7f);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStyle(Paint.Style.STROKE);
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    @Override public void setAlpha(int alpha) {
        pen.setAlpha(alpha);
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        pen.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
        switch (shape) {
            case NOW:
                lines(canvas, 4, 10, 12, 4, 20, 10, 20, 20, 4, 20, 4, 10);
                lines(canvas, 10, 20, 10, 14, 14, 14, 14, 20);
                break;
            case COLLECTION:
                canvas.drawRoundRect(new RectF(4, 8, 20, 20), 3, 3, pen);
                lines(canvas, 8, 4, 16, 4);
                lines(canvas, 10, 11, 15, 14, 10, 17, 10, 11);
                break;
            case PLUS:
                lines(canvas, 5, 12, 19, 12);
                lines(canvas, 12, 5, 12, 19);
                break;
            case GLYPH:
                pen.setStyle(Paint.Style.FILL);
                for (int x = 5; x <= 19; x += 7) {
                    for (int y = 5; y <= 19; y += 7) canvas.drawCircle(x, y, 1.65f, pen);
                }
                pen.setStyle(Paint.Style.STROKE);
                break;
            case SETTINGS:
                lines(canvas, 4, 6, 9, 6);
                lines(canvas, 13, 6, 20, 6);
                canvas.drawCircle(11, 6, 2, pen);
                lines(canvas, 4, 12, 13, 12);
                lines(canvas, 17, 12, 20, 12);
                canvas.drawCircle(15, 12, 2, pen);
                lines(canvas, 4, 18, 7, 18);
                lines(canvas, 11, 18, 20, 18);
                canvas.drawCircle(9, 18, 2, pen);
                break;
            case PLAY:
                lines(canvas, 8, 4, 20, 12, 8, 20, 8, 4);
                break;
            case STAR:
                lines(canvas, 12, 3, 14.8f, 9, 21, 10, 16.5f, 14.5f, 17.5f, 21, 12, 18, 6.5f, 21, 7.5f, 14.5f, 3, 10, 9.2f, 9, 12, 3);
                break;
            case CHECK:
                lines(canvas, 5, 12, 10, 17, 20, 7);
                break;
            case LINK:
                lines(canvas, 8, 16, 18, 6, 12, 6);
                lines(canvas, 18, 6, 18, 12);
                lines(canvas, 10, 7, 5, 7, 5, 19, 17, 19, 17, 14);
                break;
            case BACK:
                lines(canvas, 13, 5, 6, 12, 13, 19);
                lines(canvas, 6, 12, 20, 12);
                break;
        }
        canvas.restore();
    }

    private void lines(Canvas canvas, float... points) {
        path.reset();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        canvas.drawPath(path, pen);
    }
}
