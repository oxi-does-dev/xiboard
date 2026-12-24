package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;

/** Макет клавиатуры в настройках. */
final class KeyboardPreview extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Typeface serif;
    private Drawable shiftIcon;
    private Drawable enterIcon;
    private Theme theme;

    KeyboardPreview(Context context) {
        super(context);
        serif = context.getResources().getFont(R.font.serif_regular);
        paint.setTypeface(serif);
        paint.setTextAlign(Paint.Align.CENTER);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    void setTheme(Theme theme) {
        this.theme = theme;
        invalidate();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override protected void onDraw(Canvas canvas) {
        if (theme == null) return;
        float w = getWidth();
        float h = getHeight();
        float radius = dp(0); // OxiEcosystem: No-round

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.bg);
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(theme.border);
        canvas.drawRoundRect(rect, radius, radius, paint);

        float pad = dp(7);
        float stripH = dp(26);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.strip);
        rect.set(pad, pad, w - pad, pad + stripH);
        canvas.drawRoundRect(rect, dp(3), dp(3), paint);

        paint.setColor(theme.muted);
        paint.setTextSize(dp(11));
        Paint.FontMetrics fm = paint.getFontMetrics();
        float base = pad + stripH / 2f - (fm.ascent + fm.descent) / 2f;
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("привет", pad + dp(8), base, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(theme.accent);
        canvas.drawText("правда", w * 0.52f, base, paint);

        float top = pad + stripH + dp(7);
        float rowH = (h - top - pad - dp(8)) / 3f;
        String[][] rows = {
                {"й", "ц", "у", "к", "е", "н", "г", "ш"},
                {"ф", "ы", "в", "а", "п", "р", "о", "л"},
                {"↑", "я", "ч", "с", "м", "и", "→"}
        };
        for (int r = 0; r < rows.length; r++) {
            int n = rows[r].length;
            float gap = dp(2);
            float kw = (w - 2 * pad - (n - 1) * gap) / n;
            float x = pad;
            for (int i = 0; i < n; i++) {
                String label = rows[r][i];
                boolean accent = "→".equals(label) || "↑".equals(label);
                rect.set(x, top, x + kw, top + rowH - dp(2));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accent
                        ? (theme.outlineAccent ? theme.bg : theme.accent)
                        : theme.key);
                canvas.drawRoundRect(rect, dp(3), dp(3), paint);
                if (accent && theme.outlineAccent) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.2f));
                    paint.setColor(theme.accent);
                    canvas.drawRoundRect(rect, dp(3), dp(3), paint);
                } else if (!accent) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(0.8f));
                    paint.setColor(theme.border);
                    canvas.drawRoundRect(rect, dp(3), dp(3), paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accent
                        ? (theme.outlineAccent ? theme.accent : theme.onAccent)
                        : theme.text);
                int iconRes = "↑".equals(label) ? R.drawable.ic_shift
                        : "→".equals(label) ? R.drawable.ic_enter : 0;
                if (iconRes != 0) {
                    Drawable d = iconRes == R.drawable.ic_shift
                            ? shiftIcon : enterIcon;
                    if (d == null) {
                        d = getContext().getDrawable(iconRes);
                        if (d != null) d = d.mutate();
                        if (iconRes == R.drawable.ic_shift) shiftIcon = d;
                        else enterIcon = d;
                    }
                    if (d != null) {
                        float s = Math.min(rect.height(), rect.width()) * 0.5f;
                        int px = Math.max(1, Math.round(s));
                        int iconLeft = Math.round(rect.centerX() - px / 2f);
                        int iconTop = Math.round(rect.centerY() - px / 2f);
                        d.setTint(paint.getColor());
                        d.setBounds(iconLeft, iconTop,
                                iconLeft + px, iconTop + px);
                        d.draw(canvas);
                    }
                } else {
                    paint.setTextSize(Math.min(rowH * 0.58f, kw * 0.72f));
                    Paint.FontMetrics f = paint.getFontMetrics();
                    canvas.drawText(label, rect.centerX(),
                            rect.centerY() - (f.ascent + f.descent) / 2f, paint);
                }
                x += kw + gap;
            }
            top += rowH;
        }
    }
}
