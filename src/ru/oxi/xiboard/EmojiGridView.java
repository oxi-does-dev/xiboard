package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

/** Прокручиваемая сетка эмодзи: рисует только видимые строки. */
final class EmojiGridView extends View {

    interface Listener {
        void onPick(String emoji);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface emojiTypeface;
    private String[] items = new String[0];
    private Listener listener;
    private int textColor = 0xFFFFFFFF;
    private int mutedColor = 0xFF888888;
    private int pressedColor = 0x338FB0D4;
    private int pressed = -1;
    private int columns = 8;
    private float cell;
    private float radius;

    EmojiGridView(Context context) {
        super(context);
        emojiTypeface = EmojiFont.get(context);
        paint.setTextAlign(Paint.Align.CENTER);
        radius = dp(0); // OxiEcosystem: No-round
        setFocusable(false);
        setClickable(true);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setColors(int text, int muted, int pressed) {
        textColor = text;
        mutedColor = muted;
        pressedColor = pressed;
        invalidate();
    }

    void setItems(String[] items) {
        this.items = items == null ? new String[0] : items;
        pressed = -1;
        requestLayout();
        invalidate();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        try {
            int width = MeasureSpec.getSize(widthSpec);
            if (width <= 0) {
                width = Math.max(1,
                        getResources().getDisplayMetrics().widthPixels);
            }
            columns = Math.max(6, Math.min(10, (int) (width / dp(44))));
            cell = Math.max(1f, width / (float) columns);
            int rows = items.length == 0 ? 1
                    : (items.length + columns - 1) / columns;
            int height = Math.max(1, Math.round(rows * cell));
            if (items.length == 0) height += Math.round(dp(36));
            setMeasuredDimension(width, resolveSize(height, heightSpec));
        } catch (Throwable error) {
            CrashLog.write(getContext(), error);
            setMeasuredDimension(Math.max(1, getWidth()), 1);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        try {
            drawGrid(canvas);
        } catch (Throwable error) {
            CrashLog.write(getContext(), error);
        }
    }

    private void drawGrid(Canvas canvas) {
        super.onDraw(canvas);
        if (cell <= 0) return;
        float size = cell * 0.62f;
        paint.setTypeface(emojiTypeface);
        paint.setTextSize(size);
        paint.setStyle(Paint.Style.FILL);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baselineShift = -(fm.ascent + fm.descent) / 2f;

        if (items.length == 0) {
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(15));
            paint.setColor(mutedColor);
            canvas.drawText("Пока пусто — выбери любой эмодзи",
                    getWidth() / 2f, cell * 0.7f + dp(20), paint);
            return;
        }

        android.graphics.Rect clip = canvas.getClipBounds();
        int firstRow = Math.max(0, (int) (clip.top / cell));
        int lastRow = Math.min((items.length - 1) / columns,
                (int) (clip.bottom / cell));
        for (int row = firstRow; row <= lastRow; row++) {
            for (int col = 0; col < columns; col++) {
                int index = row * columns + col;
                if (index >= items.length) break;
                float left = col * cell;
                float top = row * cell;
                if (index == pressed) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(pressedColor);
                    RectF box = new RectF(left + dp(2), top + dp(2),
                            left + cell - dp(2), top + cell - dp(2));
                    canvas.drawRoundRect(box, radius, radius, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(textColor);
                paint.setTypeface(emojiTypeface);
                paint.setTextSize(size);
                canvas.drawText(items[index], left + cell / 2f,
                        top + cell / 2f + baselineShift, paint);
            }
        }
        paint.setTypeface(Typeface.DEFAULT);
    }

    private int indexAt(float x, float y) {
        if (items.length == 0 || cell <= 0) return -1;
        int col = (int) (x / cell);
        int row = (int) (y / cell);
        if (col < 0 || col >= columns || row < 0) return -1;
        int index = row * columns + col;
        return index >= 0 && index < items.length ? index : -1;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                pressed = indexAt(e.getX(), e.getY());
                if (pressed >= 0) {
                    invalidate();
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_MOVE: {
                int index = indexAt(e.getX(), e.getY());
                if (index != pressed) {
                    pressed = index;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int index = indexAt(e.getX(), e.getY());
                if (index >= 0 && index == pressed && listener != null) {
                    listener.onPick(items[index]);
                }
                pressed = -1;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                pressed = -1;
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }
}
