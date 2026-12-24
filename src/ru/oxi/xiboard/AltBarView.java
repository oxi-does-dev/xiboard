package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Плавающий попап вариантов долгого нажатия. Показывается прямо над
 * нажатой клавишей, по центру её столбца: даже для верхнего ряда он
 * остаётся над клавишей, а не под пальцем. Палец сдвигают вверх и
 * выбирают вариант, отпускание вставляет выбранное.
 */
final class AltBarView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface emojiTypeface;
    private final RectF box = new RectF();
    private Theme theme;
    private String[] labels = new String[0];
    private int selected = -1;
    private float centerX = -1f;
    private float textScale = 100f;
    private float radius = 0f; // OxiEcosystem: No-round

    AltBarView(Context context) {
        super(context);
        emojiTypeface = EmojiFont.get(context);
        radius = 0f; // OxiEcosystem: No-round
        paint.setTextAlign(Paint.Align.CENTER);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
    }

    void configure(Theme theme, float textScale) {
        this.theme = theme;
        this.textScale = textScale > 0 ? textScale : 100f;
        invalidate();
    }

    void show(String[] labels, int selected, float centerX) {
        this.labels = labels == null ? new String[0] : labels;
        this.selected = selected;
        this.centerX = centerX;
        setVisibility(this.labels.length == 0 ? GONE : VISIBLE);
        invalidate();
    }

    void select(int index) {
        if (selected == index) return;
        selected = index;
        invalidate();
    }

    void clear() {
        labels = new String[0];
        selected = -1;
        setVisibility(GONE);
    }

    /**
     * Общая геометрия для отрисовки и попаданий. Возвращает плитки в
     * координатах полосы: y от 0 до height. KeyboardView сдвигает их выше
     * себя (в отрицательные y), чтобы палец мог туда дотянуться.
     */
    static RectF[] layout(int width, int height, int count, float centerX,
                          float density) {
        if (count <= 0 || width <= 0 || height <= 0) return new RectF[0];
        float densitySafe = density > 0 ? density : 1f;
        float pad = 2f * densitySafe;
        float gap = 2f * densitySafe;
        float available = Math.max(1f, width - 2f * pad);
        float cell = (available - (count - 1) * gap) / count;
        cell = Math.min(cell, 64f * densitySafe);
        cell = Math.max(1f, cell);
        float total = count * cell + (count - 1) * gap;
        float left = centerX - total / 2f;
        if (left < pad) left = pad;
        if (left + total > width - pad) left = width - pad - total;
        if (left < pad) left = pad;
        RectF[] out = new RectF[count];
        float top = pad;
        float bottom = Math.max(top + 1f, height - pad);
        for (int i = 0; i < count; i++) {
            float l = left + i * (cell + gap);
            out[i] = new RectF(l, top, l + cell, bottom);
        }
        return out;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (theme == null || labels.length == 0) return;
        try {
            drawBar(canvas);
        } catch (Throwable error) {
            CrashLog.write(getContext(), error);
        }
    }

    private void drawBar(Canvas canvas) {
        RectF[] rects = layout(getWidth(), getHeight(), labels.length,
                centerX < 0 ? getWidth() / 2f : centerX,
                getResources().getDisplayMetrics().density);
        if (rects.length == 0) return;

        // Фон только под плитками: остальная часть вьюхи прозрачна,
        // поэтому попап выглядит привязанным к клавише, а не полосой.
        float density = getResources().getDisplayMetrics().density;
        float pad = 2f * density;
        box.set(Math.max(0f, rects[0].left - pad), 0f,
                Math.min(getWidth(), rects[rects.length - 1].right + pad),
                getHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.strip);
        canvas.drawRoundRect(box, radius * 1.4f, radius * 1.4f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, 1.0f * density));
        paint.setColor(theme.border);
        canvas.drawRoundRect(box, radius * 1.4f, radius * 1.4f, paint);

        int accent = theme.accent;
        int accentFill = theme.accentFill();
        int accentText = theme.accentText();
        Paint.FontMetrics metrics;
        for (int i = 0; i < rects.length; i++) {
            RectF r = rects[i];
            boolean active = i == selected;
            box.set(r);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active ? accentFill : theme.special);
            canvas.drawRoundRect(box, radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, 1.2f * getResources()
                    .getDisplayMetrics().density));
            paint.setColor(active ? accent : theme.border);
            canvas.drawRoundRect(box, radius, radius, paint);

            String text = labels[i];
            if (text == null || text.isEmpty()) continue;
            paint.setStyle(Paint.Style.FILL);
            boolean emoji = text.length() >= 2
                    && Character.isHighSurrogate(text.charAt(0));
            paint.setTypeface(emoji ? emojiTypeface : Typeface.DEFAULT);
            paint.setColor(active ? accentText : theme.text);
            float size = emoji ? r.height() * 0.55f
                    : text.length() == 1 ? r.height() * 0.52f
                    : text.length() == 2 ? r.height() * 0.36f
                    : r.height() * 0.24f;
            size = size * textScale / 100f;
            size = Math.min(size, r.width() * 0.80f);
            paint.setTextSize(Math.max(1f, size));
            float limit = r.width() - 4f;
            while (paint.measureText(text) > limit && size > 8f) {
                size -= 0.5f;
                paint.setTextSize(size);
            }
            metrics = paint.getFontMetrics();
            canvas.drawText(text, r.centerX(),
                    r.centerY() - (metrics.ascent + metrics.descent) / 2f,
                    paint);
            paint.setTypeface(Typeface.DEFAULT);
        }
    }
}
