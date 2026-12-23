package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.View;

/** Иконки в полосе подсказок: шестерёнка, микрофон, буфер обмена, эмодзи. */
final class GlyphView extends View {

    static final int GEAR = 0;
    static final int MIC = 1;
    static final int CLIPBOARD = 2;
    static final int EMOJI = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color = 0xFFFFFFFF;
    private int kind = GEAR;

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

    void setKind(int kind) {
        this.kind = kind;
        invalidate();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) * 0.30f;
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(1.5f), r * 0.20f));

        if (kind == MIC) {
            drawMic(canvas, cx, cy, r);
        } else if (kind == CLIPBOARD) {
            drawClipboard(canvas, cx, cy, r);
        } else if (kind == EMOJI) {
            drawEmoji(canvas, cx, cy, r);
        } else {
            drawGear(canvas, cx, cy, r);
        }
    }

    private void drawGear(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(1.5f), r * 0.24f));
        for (int i = 0; i < 8; i++) {
            canvas.save();
            canvas.rotate(i * 45f, cx, cy);
            canvas.drawLine(cx, cy - r * 1.02f, cx, cy - r * 1.52f, paint);
            canvas.restore();
        }
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStrokeWidth(Math.max(dp(1.2f), r * 0.16f));
        canvas.drawCircle(cx, cy, r * 0.36f, paint);
    }

    private void drawMic(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.FILL);
        RectF body = new RectF(cx - r * 0.36f, cy - r * 1.00f,
                cx + r * 0.36f, cy + r * 0.18f);
        canvas.drawRoundRect(body, r * 0.36f, r * 0.36f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(1.4f), r * 0.18f));
        RectF arc = new RectF(cx - r * 0.72f, cy - r * 0.38f,
                cx + r * 0.72f, cy + r * 0.78f);
        canvas.drawArc(arc, 0, 180, false, paint);
        canvas.drawLine(cx, cy + r * 0.78f, cx, cy + r * 1.16f, paint);
        canvas.drawLine(cx - r * 0.34f, cy + r * 1.16f,
                cx + r * 0.34f, cy + r * 1.16f, paint);
    }

    private void drawClipboard(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(1.4f), r * 0.17f));
        RectF board = new RectF(cx - r * 0.62f, cy - r * 0.74f,
                cx + r * 0.62f, cy + r * 1.02f);
        canvas.drawRoundRect(board, r * 0.16f, r * 0.16f, paint);
        RectF clip = new RectF(cx - r * 0.30f, cy - r * 1.02f,
                cx + r * 0.30f, cy - r * 0.48f);
        canvas.drawRoundRect(clip, r * 0.12f, r * 0.12f, paint);
        paint.setStrokeWidth(Math.max(dp(1.2f), r * 0.12f));
        canvas.drawLine(cx - r * 0.34f, cy - r * 0.12f,
                cx + r * 0.34f, cy - r * 0.12f, paint);
        canvas.drawLine(cx - r * 0.34f, cy + r * 0.30f,
                cx + r * 0.34f, cy + r * 0.30f, paint);
        canvas.drawLine(cx - r * 0.34f, cy + r * 0.72f,
                cx + r * 0.12f, cy + r * 0.72f, paint);
    }

    private void drawEmoji(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(1.4f), r * 0.18f));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        float eye = Math.max(dp(1.2f), r * 0.13f);
        canvas.drawCircle(cx - r * 0.36f, cy - r * 0.22f, eye, paint);
        canvas.drawCircle(cx + r * 0.36f, cy - r * 0.22f, eye, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(dp(1.3f), r * 0.16f));
        RectF mouth = new RectF(cx - r * 0.48f, cy - r * 0.04f,
                cx + r * 0.48f, cy + r * 0.58f);
        canvas.drawArc(mouth, 15, 150, false, paint);
    }
}
