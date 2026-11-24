package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.View;

/** Шестерёнка: в серифе нет символа, поэтому рисуется вручную. */
final class GlyphView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color = 0xFFFFFFFF;

    GlyphView(Context context) {
        super(context);
        setFocusable(false);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void setColor(int color) {
        this.color = color;
        invalidate();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) * 0.27f;
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(dp(1.5f), r * 0.24f));

        for (int i = 0; i < 8; i++) {
            canvas.save();
            canvas.rotate(i * 45f, cx, cy);
            canvas.drawLine(cx, cy - r * 1.02f, cx, cy - r * 1.52f, paint);
            canvas.restore();
        }
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStrokeWidth(Math.max(dp(1.2f), r * 0.16f));
        canvas.drawCircle(cx, cy, r * 0.36f, paint);
    }
}
