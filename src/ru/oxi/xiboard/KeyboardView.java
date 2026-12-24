package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Клавиатура на Canvas: отрисовка и обработка касаний. */
final class KeyboardView extends View {

    interface Host {
        void onText(String text);
        /**
         * Свайп: буквы под пальцем плюс сам путь и центры клавиш.
         * Геометрия помогает отличить «дела» от «детка». Координаты
         * могут быть null, если путь не записался.
         */
        void onSwipe(String letters, float[] xs, float[] ys,
                     java.util.Map<Character, float[]> centers, float keySize);
        void onBackspace();
        void onSpace();
        void onEnter();
        void onShift();
        void onShiftLong();
        void onLang();
        void onLangLong();
        /** Сдвинуть курсор на chars символов: свайп по пробелу. */
        void onMoveCursor(int chars);
        void onPage(int page);
        void feedback(boolean longPress);
        /** Высота верхней полосы вариантов в пикселях. */
        int altBarHeight();
        /** Показать варианты над клавиатурой; центр — в координатах клавиатуры. */
        void onAltShow(String[] labels, int selected, float centerX,
                       float anchorBottom);
        void onAltSelect(int selected);
        void onAltHide();
    }

    private static final long MIN_LONG_PRESS_MS = 200;
    private static final long MIN_REPEAT_DELAY_MS = 150;
    private static final long MIN_REPEAT_EVERY_MS = 25;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();
    private Typeface typeface;
    private final Typeface emojiTypeface;

    private List<List<KeyboardLayout.Key>> rows = new ArrayList<>();
    private RectF[][] rects = new RectF[0][];
    private int layoutW = -1, layoutH = -1;
    private float layoutRowHeight = -1;
    private List<List<KeyboardLayout.Key>> layoutRows;
    /** Новая раскладка ждёт, пока все пальцы отпустят клавиши. */
    private List<List<KeyboardLayout.Key>> pendingRows;
    private boolean pendingShift;
    private boolean pendingShiftLocked;
    private boolean shiftLocked;
    private Theme theme;
    private Host host;

    private float rowHeight;
    private float baseRowHeight;
    private float gapX, gapY, padX, padY, radius;
    private boolean borders = true;
    private boolean popup = true;
    private boolean swipeSpace = true;
    private boolean gesture = true;
    private boolean shiftLockEnabled = true;
    private boolean shiftActive;
    private long longPressMs = 360;
    private long repeatDelayMs = 380;
    private long repeatEveryMs = 55;
    private int textScale = 100;

    /** Одно касание: у каждого пальца своё состояние. */
    private static final class Tap {
        final int pointerId;
        final KeyboardLayout.Key key;
        final RectF rect;
        final float downX, downY;
        final long downTime;
        final StringBuilder gestureText = new StringBuilder();
        /** Сырой путь пальца для геометрического распознавания. */
        final ArrayList<Float> gestureX = new ArrayList<>();
        final ArrayList<Float> gestureY = new ArrayList<>();
        float lastX, lastY;
        boolean longFired;
        boolean swiped;
        boolean gestureTyping;
        boolean backspaceDown;
        boolean moved;

        Tap(int pointerId, KeyboardLayout.Key key, RectF rect, float x, float y) {
            this.pointerId = pointerId;
            this.key = key;
            this.rect = rect;
            this.downX = x;
            this.downY = y;
            this.lastX = x;
            this.lastY = y;
            this.downTime = SystemClock.uptimeMillis();
        }
    }

    private final java.util.LinkedHashMap<Integer, Tap> taps =
            new java.util.LinkedHashMap<>();
    private Tap primary;
    private RectF pressedRect;
    private String popupText;
    /** Варианты долгого нажатия, если у клавиши их несколько. */
    private RectF[] altRects;
    private String[] altLabels;
    private String[] altOutputs;
    private int altSelected = -1;
    private float swipeThreshold;
    /** Кэш векторных иконок клавиш (shift, backspace, enter, эмодзи). */
    private final SparseArray<Drawable> iconDrawables = new SparseArray<>();

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            Tap tap = primary;
            if (tap == null || taps.get(tap.pointerId) != tap || host == null) return;
            if (tap.key.action == KeyboardLayout.A_SHIFT && shiftLockEnabled) {
                tap.longFired = true;
                host.onShiftLong();
                host.feedback(true);
                invalidate();
                return;
            }
            if (tap.key.action == KeyboardLayout.A_LANG) {
                tap.longFired = true;
                popupText = null;
                host.onLangLong();
                host.feedback(true);
                invalidate();
                return;
            }
            if (tap.key.action == KeyboardLayout.A_CHAR
                    && tap.key.alts != null && tap.key.alts.length > 0) {
                tap.longFired = true;
                popupText = null;
                // Сама клавиша — первый вариант. Поэтому долгое нажатие
                // не вставляет верхний символ сразу: сначала показываем
                // «е ё» (или «@ ©»), а выбор делается сдвигом пальца.
                boolean base = tap.key.output != null && !tap.key.output.isEmpty();
                int extra = base ? 1 : 0;
                altOutputs = new String[tap.key.alts.length + extra];
                altLabels = new String[altOutputs.length];
                if (base) {
                    altOutputs[0] = tap.key.output;
                    altLabels[0] = tap.key.label;
                }
                for (int i = 0; i < tap.key.alts.length; i++) {
                    int at = i + extra;
                    altOutputs[at] = tap.key.alts[i];
                    altLabels[at] = tap.key.altLabels != null
                            && i < tap.key.altLabels.length
                            && tap.key.altLabels[i] != null
                            && !tap.key.altLabels[i].isEmpty()
                            ? tap.key.altLabels[i] : tap.key.alts[i];
                }
                altSelected = 0;
                altRects = buildAltRects();
                if (host != null && pressedRect != null) {
                    host.onAltShow(altLabels, altSelected,
                            pressedRect.centerX(), altAnchorBottom());
                }
                // Символ вставляется при отпускании, как в HeliBoard:
                // пока палец на клавише, можно передумать и сдвинуть его.
                host.feedback(true);
                invalidate();
            } else if (tap.key.longOutput != null
                    && !tap.key.longOutput.isEmpty()) {
                tap.longFired = true;
                popupText = tap.key.longLabel == null
                        ? tap.key.longOutput : tap.key.longLabel;
                host.feedback(true);
                invalidate();
            }
        }
    };

    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            Tap tap = primary;
            if (tap == null || taps.get(tap.pointerId) != tap || host == null) return;
            if (tap.key.action != KeyboardLayout.A_BACKSPACE || tap.longFired) return;
            host.onBackspace();
            handler.postDelayed(this, repeatEveryMs);
        }
    };

    KeyboardView(Context context) {
        super(context);
        setFocusable(false);
        setFocusableInTouchMode(false);
        emojiTypeface = EmojiFont.get(context);
        typeface = Typeface.create("serif", Typeface.NORMAL);
        paint.setTypeface(typeface);
        paint.setTextAlign(Paint.Align.CENTER);
        swipeThreshold = dp(48);
        radius = dp(0); // OxiEcosystem: No-round
        gapX = dp(2);
        gapY = dp(3);
        padX = dp(2);
        padY = dp(2);
        baseRowHeight = dp(54);
        rowHeight = baseRowHeight;
    }

    void setHost(Host host) {
        this.host = host;
    }

    void configure(Theme theme, Prefs.Look look) {
        this.theme = theme;
        this.baseRowHeight = dp(look.height);
        this.rowHeight = baseRowHeight;
        this.borders = look.borders;
        this.popup = look.popup;
        this.swipeSpace = look.swipeSpace;
        this.gesture = look.gesture;
        this.shiftLockEnabled = look.shiftLock;
        this.gapX = dp(look.gapX);
        this.gapY = dp(look.gapY);
        this.padX = dp(look.padX);
        this.padY = dp(look.padY);
        this.radius = dp(look.radius);
        this.textScale = look.textScale;
        this.longPressMs = Math.max(MIN_LONG_PRESS_MS, look.longPressMs);
        this.repeatDelayMs = Math.max(MIN_REPEAT_DELAY_MS, look.repeatDelayMs);
        this.repeatEveryMs = Math.max(MIN_REPEAT_EVERY_MS, look.repeatEveryMs);
        this.swipeThreshold = dp(look.swipeThresholdDp);
        this.typeface = typeface(look.font, theme);
        paint.setTypeface(this.typeface);
        layoutW = -1;
        layoutH = -1;
        requestLayout();
        invalidate();
    }

    private Typeface typeface(int font, Theme theme) {
        switch (font) {
            case 1: return Typeface.create("sans-serif", Typeface.NORMAL);
            case 2: return Typeface.create("monospace", Typeface.NORMAL);
            case 3: return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
            case 4: return Typeface.create("serif", Typeface.BOLD);
            default: return getResources().getFont(R.font.serif_regular);
        }
    }

    void setRows(List<List<KeyboardLayout.Key>> rows, boolean shiftActive) {
        setRows(rows, shiftActive, false);
    }

    void setRows(List<List<KeyboardLayout.Key>> rows, boolean shiftActive,
                 boolean shiftLocked) {
        // Нельзя менять сетку под пальцем: иначе второй палец при быстром
        // вводе теряется, когда Shift снимается после первой буквы.
        if (!taps.isEmpty()) {
            pendingRows = rows;
            pendingShift = shiftActive;
            pendingShiftLocked = shiftLocked;
            return;
        }
        applyRows(rows, shiftActive, shiftLocked);
    }

    private void applyRows(List<List<KeyboardLayout.Key>> rows,
                           boolean shiftActive, boolean shiftLocked) {
        pendingRows = null;
        this.rows = rows == null ? new ArrayList<List<KeyboardLayout.Key>>() : rows;
        this.shiftActive = shiftActive;
        this.shiftLocked = shiftLocked;
        taps.clear();
        primary = null;
        pressedRect = null;
        popupText = null;
        altRects = null;
        altOutputs = null;
        altLabels = null;
        altSelected = -1;
        if (host != null) host.onAltHide();
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(repeat);
        requestLayout();
        invalidate();
    }

    private void applyRows(List<List<KeyboardLayout.Key>> rows, boolean shiftActive) {
        applyRows(rows, shiftActive, false);
    }

    /** Сменить страницу или язык сразу, даже если другой палец ещё на клавише. */
    void setRowsNow(List<List<KeyboardLayout.Key>> rows, boolean shiftActive) {
        applyRows(rows, shiftActive, false);
    }

    void setRowsNow(List<List<KeyboardLayout.Key>> rows, boolean shiftActive,
                    boolean shiftLocked) {
        applyRows(rows, shiftActive, shiftLocked);
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) w = 1080;
        int n = Math.max(1, rows.size());
        float rh = baseRowHeight > 0 ? baseRowHeight : rowHeight;
        int h = Math.round(n * rh + (n - 1) * gapY + 2 * padY);

        // В альбомной ориентации клавиатура не должна вылезать за экран:
        // все ряды поджимаются одинаково, без нижнего предела, из-за
        // которого последний ряд раньше обрезался.
        int mode = MeasureSpec.getMode(heightSpec);
        int available = MeasureSpec.getSize(heightSpec);
        if (mode != MeasureSpec.UNSPECIFIED && available > 0 && h > available) {
            float fit = (available - 2 * padY - (n - 1) * gapY) / n;
            rh = Math.max(1f, fit);
            h = Math.round(n * rh + (n - 1) * gapY + 2 * padY);
        }
        rowHeight = rh;
        setMeasuredDimension(w, h);
    }

    /** Пересобрать сетку только при смене размера, раскладки или высоты ряда. */
    private void ensureLayout(int w, int h) {
        if (rects != null && layoutW == w && layoutH == h
                && layoutRows == rows && layoutRowHeight == rowHeight) {
            return;
        }
        layoutKeys(w, h);
        layoutW = w;
        layoutH = h;
        layoutRows = rows;
        layoutRowHeight = rowHeight;
    }

    private void layoutKeys(int w, int h) {
        int n = rows.size();
        if (n == 0) {
            rects = new RectF[0][];
            return;
        }
        float top = padY;
        RectF[][] out = new RectF[n][];
        for (int r = 0; r < n; r++) {
            List<KeyboardLayout.Key> row = rows.get(r);
            float flexTotal = 0;
            float fixedTotal = 0;
            for (KeyboardLayout.Key k : row) {
                if (k.fixed > 0) fixedTotal += dp(k.fixed);
                else flexTotal += k.weight;
            }
            if (flexTotal <= 0) flexTotal = 1;
            float available = w - 2 * padX - Math.max(0, row.size() - 1) * gapX;
            // Клавиши с фиксированной шириной (backspace, Enter, shift)
            // занимают одно и то же место на всех страницах.
            float fixed = Math.min(fixedTotal, available);
            float fixedScale = fixedTotal > 0 ? fixed / fixedTotal : 0;
            float scale = Math.max(0, available - fixed) / flexTotal;
            float left = padX;
            out[r] = new RectF[row.size()];
            for (int i = 0; i < row.size(); i++) {
                KeyboardLayout.Key key = row.get(i);
                float kw = key.fixed > 0
                        ? dp(key.fixed) * fixedScale
                        : key.weight * scale;
                out[r][i] = new RectF(left, top, left + kw, top + rowHeight);
                left += kw + gapX;
            }
            top += rowHeight + gapY;
        }
        rects = out;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (theme == null) return;
        canvas.drawColor(theme.bg);
        ensureLayout(getWidth(), getHeight());

        for (int r = 0; r < rows.size(); r++) {
            List<KeyboardLayout.Key> row = rows.get(r);
            for (int i = 0; i < row.size(); i++) {
                drawKey(canvas, row.get(i), rects[r][i]);
            }
        }
        drawPopup(canvas);
    }

    private boolean isAccentKey(KeyboardLayout.Key k) {
        return k.action == KeyboardLayout.A_ENTER
                || (k.action == KeyboardLayout.A_SHIFT && shiftActive);
    }

    private void drawKey(Canvas canvas, KeyboardLayout.Key k, RectF r) {
        boolean accent = isAccentKey(k);
        boolean special = k.action != KeyboardLayout.A_CHAR;
        boolean down = isPressed(k);

        int fill;
        if (k.fillColor != 0) {
            fill = down ? dim(k.fillColor) : k.fillColor;
        } else if (accent) {
            fill = theme.outlineAccent
                    ? (down ? theme.specialPressed : theme.bg)
                    : (down ? dim(theme.accent) : theme.accent);
        } else if (special) {
            fill = down ? theme.specialPressed : theme.special;
        } else {
            fill = down ? theme.keyPressed : theme.key;
        }

        tmp.set(r);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawRoundRect(tmp, radius, radius, paint);

        if (accent && theme.outlineAccent) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(1.2f)));
            paint.setColor(theme.accent);
            canvas.drawRoundRect(tmp, radius, radius, paint);
        } else if (borders && !accent) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(0.8f)));
            paint.setColor(theme.border);
            canvas.drawRoundRect(tmp, radius, radius, paint);
        }

        int iconRes = 0;
        if (k.icon == KeyboardLayout.ICON_EMOJI) {
            iconRes = R.drawable.ic_smiley;
        } else if (k.action == KeyboardLayout.A_SHIFT) {
            iconRes = R.drawable.ic_shift;
        } else if (k.action == KeyboardLayout.A_BACKSPACE) {
            iconRes = R.drawable.ic_backspace;
        } else if (k.action == KeyboardLayout.A_ENTER && isEnterArrow(k.label)) {
            iconRes = R.drawable.ic_enter;
        }
        if (iconRes != 0) {
            int color;
            if (k.textColor != 0) color = k.textColor;
            else if (accent) color = theme.outlineAccent ? theme.accent : theme.onAccent;
            else color = theme.text;
            float iconScale = k.action == KeyboardLayout.A_SHIFT ? 0.44f : 0.46f;
            drawIcon(canvas, iconRes, r, color, iconScale);
            // Caps Lock заметен: под стрелкой появляется короткая черта.
            if (k.action == KeyboardLayout.A_SHIFT && shiftLocked) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                float bw = r.width() * 0.28f;
                float bh = Math.max(dp(2f), dp(2.4f));
                float by = r.bottom - dp(8);
                tmp.set(r.centerX() - bw / 2f, by,
                        r.centerX() + bw / 2f, by + bh);
                canvas.drawRoundRect(tmp, bh, bh, paint);
            }
            return;
        }

        String label = k.label;
        if (label.isEmpty()) return;

        boolean emoji = label.length() >= 2
                && Character.isHighSurrogate(label.charAt(0));
        paint.setTypeface(emoji ? emojiTypeface : typeface);

        int color;
        if (k.textColor != 0) color = k.textColor;
        else if (accent) color = theme.outlineAccent ? theme.accent : theme.onAccent;
        else if (k.action == KeyboardLayout.A_SPACE) color = theme.muted;
        else color = theme.text;
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);

        float size = rowHeight * (emoji ? 0.46f
                : label.length() == 1 ? 0.60f
                : label.length() == 2 ? 0.42f : 0.30f);
        int scale = k.textSize > 0 ? k.textSize : textScale;
        size = size * scale / 100f;
        float widthRatio = label.length() == 1 ? 0.80f
                : label.length() == 2 ? 0.58f : 0.44f;
        size = Math.min(size, r.width() * widthRatio);
        paint.setTextSize(size);
        float limit = r.width() - dp(6);
        while (paint.measureText(label) > limit && size > dp(10)) {
            size -= dp(0.5f);
            paint.setTextSize(size);
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = r.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, r.centerX(), baseline, paint);
        paint.setTypeface(typeface);
    }

    /** Enter с текстом действия («отправить», «готово»...) рисуем текстом. */
    private static boolean isEnterArrow(String label) {
        if (label == null) return true;
        String s = label.trim();
        return s.isEmpty() || "\u2192".equals(s)
                || "\u21B5".equals(s) || "\u23CE".equals(s);
    }

    /** Нарисовать векторную иконку по центру клавиши. */
    private void drawIcon(Canvas canvas, int resId, RectF r, int color,
                          float scale) {
        Drawable d = iconDrawables.get(resId);
        if (d == null) {
            try {
                d = getContext().getDrawable(resId);
            } catch (Throwable ignored) {
                d = null;
            }
            if (d == null) return;
            d = d.mutate();
            iconDrawables.put(resId, d);
        }
        float size = Math.min(r.height(), r.width()) * scale;
        if (size <= 0f) return;
        int px = Math.max(1, Math.round(size));
        int left = Math.round(r.centerX() - px / 2f);
        int top = Math.round(r.centerY() - px / 2f);
        d.setTint(color);
        d.setBounds(left, top, left + px, top + px);
        d.draw(canvas);
    }

    private void drawPopup(Canvas canvas) {
        if (theme == null) return;
        if (!popup || popupText == null || pressedRect == null) return;
        float h = rowHeight * 1.30f;
        float w = Math.max(pressedRect.width(), rowHeight * 1.10f);
        float cx = pressedRect.centerX();
        float left = cx - w / 2f;
        if (left < padX) left = padX;
        if (left + w > getWidth() - padX) left = getWidth() - padX - w;
        float top = pressedRect.top - h - dp(6);
        // У верхнего ряда сверху места нет. Лучше не показывать превью,
        // чем рисовать его под пальцем. Для второго ряда прижимаем превью
        // к верху клавиатуры — оно всё равно остаётся выше пальца.
        if (top < 0) {
            if (pressedRect.top < rowHeight) return;
            top = 0;
        }
        RectF box = new RectF(left, top, left + w, top + h);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.special);
        canvas.drawRoundRect(box, radius * 1.2f, radius * 1.2f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(theme.accent);
        canvas.drawRoundRect(box, radius * 1.2f, radius * 1.2f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.text);
        boolean emoji = popupText.length() >= 2
                && Character.isHighSurrogate(popupText.charAt(0));
        paint.setTypeface(emoji ? emojiTypeface : typeface);
        float size = emoji ? rowHeight * 0.62f
                : popupText.length() == 1 ? rowHeight * 0.62f : rowHeight * 0.34f;
        size = size * textScale / 100f;
        paint.setTextSize(size);
        Paint.FontMetrics fm = paint.getFontMetrics();
        canvas.drawText(popupText, box.centerX(),
                box.centerY() - (fm.ascent + fm.descent) / 2f, paint);
        paint.setTypeface(typeface);
    }

    /** Нижний край попапа: чуть находит на верхний край клавиши. */
    private float altAnchorBottom() {
        return (pressedRect == null ? 0f : pressedRect.top) + dp(2);
    }

    /** Собрать попап вариантов прямо над нажатой клавишей. */
    private RectF[] buildAltRects() {
        if (altOutputs == null || altOutputs.length == 0
                || pressedRect == null || getWidth() <= 0) {
            return new RectF[0];
        }
        int barH = host == null ? 0 : host.altBarHeight();
        if (barH <= 0) barH = Math.max(1, Math.round(rowHeight));
        float density = getResources().getDisplayMetrics().density;
        RectF[] out = AltBarView.layout(getWidth(), barH,
                altOutputs.length, pressedRect.centerX(), density);
        // Попап лежит выше клавиши, его низ — на altAnchorBottom().
        float top = altAnchorBottom() - barH;
        for (RectF rect : out) rect.offset(0, top);
        return out;
    }

    /**
     * Вариант под пальцем. Как только палец выше клавиши, выбор идёт по
     * горизонтальной зоне плитки: не нужно точно попадать в саму плитку
     * по вертикали. Вне плиток слева/справа берём крайний вариант.
     */
    private int altIndexAt(float x, float y) {
        if (altRects == null || altRects.length == 0) return -1;
        if (pressedRect != null && pressedRect.contains(x, y)) return -1;
        // Ниже верхнего края клавиши варианты не выбираем: можно отвести
        // палец в сторону и отменить ввод.
        if (pressedRect != null && y > pressedRect.top + dp(2)) return -1;
        int best = -1;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < altRects.length; i++) {
            RectF r = altRects[i];
            if (x >= r.left && x <= r.right) return i;
            float dx = x < r.left ? r.left - x : x - r.right;
            if (dx < bestDistance) {
                bestDistance = dx;
                best = i;
            }
        }
        return best;
    }

    private int dim(int color) {
        int r = (int) (((color >> 16) & 0xFF) * 0.72);
        int g = (int) (((color >> 8) & 0xFF) * 0.72);
        int b = (int) ((color & 0xFF) * 0.72);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private KeyboardLayout.Key keyAt(float x, float y) {
        if (getWidth() > 0 && getHeight() > 0) ensureLayout(getWidth(), getHeight());
        int rowsCount = Math.min(rects.length, rows.size());
        for (int r = 0; r < rowsCount; r++) {
            RectF[] line = rects[r];
            if (line == null) continue;
            List<KeyboardLayout.Key> row = rows.get(r);
            int keys = Math.min(line.length, row.size());
            for (int i = 0; i < keys; i++) {
                if (line[i] != null && line[i].contains(x, y)) return row.get(i);
            }
        }
        // Попадание в щель между клавишами: отдаём ближайшей клавише,
        // чтобы на клавиатуре не было мёртвых зон.
        KeyboardLayout.Key nearest = null;
        float best = Float.MAX_VALUE;
        for (int r = 0; r < rowsCount; r++) {
            RectF[] line = rects[r];
            if (line == null) continue;
            List<KeyboardLayout.Key> row = rows.get(r);
            int keys = Math.min(line.length, row.size());
            for (int i = 0; i < keys; i++) {
                RectF box = line[i];
                if (box == null) continue;
                float dx = x < box.left ? box.left - x
                        : (x > box.right ? x - box.right : 0);
                float dy = y < box.top ? box.top - y
                        : (y > box.bottom ? y - box.bottom : 0);
                float d = dx * dx + dy * dy;
                if (d < best) {
                    best = d;
                    nearest = row.get(i);
                }
            }
        }
        float limit = dp(14);
        return best <= limit * limit ? nearest : null;
    }

    private RectF rectOf(KeyboardLayout.Key key) {
        if (getWidth() > 0 && getHeight() > 0) ensureLayout(getWidth(), getHeight());
        int rowsCount = Math.min(rects.length, rows.size());
        for (int r = 0; r < rowsCount; r++) {
            RectF[] line = rects[r];
            if (line == null) continue;
            List<KeyboardLayout.Key> row = rows.get(r);
            int keys = Math.min(line.length, row.size());
            for (int i = 0; i < keys; i++) {
                if (row.get(i) == key) return line[i];
            }
        }
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                return beginTap(e.getPointerId(0), e.getX(), e.getY());
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = e.getActionIndex();
                beginTap(e.getPointerId(index), e.getX(index), e.getY(index));
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    Tap tap = taps.get(e.getPointerId(i));
                    if (tap != null) moveTap(tap, e.getX(i), e.getY(i));
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int index = e.getActionIndex();
                Tap tap = taps.get(e.getPointerId(index));
                if (tap != null) finishTap(tap, e.getX(index), e.getY(index));
                return true;
            }
            case MotionEvent.ACTION_UP: {
                Tap tap = taps.get(e.getPointerId(0));
                if (tap != null) finishTap(tap, e.getX(), e.getY());
                reset();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                reset();
                return true;
            }
            default:
                return true;
        }
    }

    private boolean beginTap(int pointerId, float x, float y) {
        if (taps.containsKey(pointerId)) return true;
        KeyboardLayout.Key key = keyAt(x, y);
        if (key == null) return true;

        Tap tap = new Tap(pointerId, key, rectOf(key), x, y);
        taps.put(pointerId, tap);
        if (host != null) host.feedback(false);

        if (primary == null) {
            primary = tap;
            pressedRect = tap.rect;
            altRects = null;
            altOutputs = null;
            altLabels = null;
            altSelected = -1;
            popupText = popup && key.icon == KeyboardLayout.ICON_NONE
                    && key.action == KeyboardLayout.A_CHAR ? key.label : null;
            if (key.action == KeyboardLayout.A_BACKSPACE) {
                tap.backspaceDown = true;
                if (host != null) host.onBackspace();
                handler.postDelayed(repeat, repeatDelayMs);
            } else {
                handler.postDelayed(longPress, longPressMs);
            }
        } else if (key.action == KeyboardLayout.A_BACKSPACE) {
            // Второй палец на backspace удаляет сразу, без повтора.
            tap.backspaceDown = true;
            if (host != null) host.onBackspace();
        }
        invalidate();
        return true;
    }

    private void moveTap(Tap tap, float x, float y) {
        if (tap != primary) {
            if (Math.hypot(x - tap.downX, y - tap.downY) > swipeThreshold) {
                tap.moved = true;
            }
            return;
        }

        float dx = x - tap.downX;
        float dy = y - tap.downY;
        if (tap.longFired && altRects != null) {
            int selected = altIndexAt(x, y);
            if (selected < 0 && pressedRect != null
                    && pressedRect.contains(x, y)) {
                selected = 0;
            }
            if (selected != altSelected) {
                altSelected = selected;
                if (host != null) host.onAltSelect(selected);
                invalidate();
            }
            return;
        }
        if (swipeSpace && tap.key.action == KeyboardLayout.A_SPACE
                && Math.abs(dx) > swipeThreshold && Math.abs(dx) > Math.abs(dy)) {
            if (!tap.swiped) {
                tap.swiped = true;
                popupText = null;
                handler.removeCallbacks(longPress);
                invalidate();
            }
        }
        if (gesture && !tap.gestureTyping && !tap.longFired && !tap.swiped
                && isGestureLetter(tap.key)
                && Math.hypot(dx, dy) > swipeThreshold) {
            tap.gestureTyping = true;
            popupText = null;
            handler.removeCallbacks(longPress);
            addGestureKey(tap, tap.key);
            collectGesture(tap, tap.downX, tap.downY, x, y);
            invalidate();
        } else if (tap.gestureTyping) {
            collectGesture(tap, tap.lastX, tap.lastY, x, y);
        }
        if (tap.gestureTyping) {
            tap.lastX = x;
            tap.lastY = y;
        }
    }

    private void finishTap(Tap tap, float x, float y) {
        taps.remove(tap.pointerId);
        boolean wasPrimary = tap == primary;
        if (wasPrimary) {
            handler.removeCallbacks(longPress);
            handler.removeCallbacks(repeat);
        }

        if (tap.gestureTyping) {
            collectGesture(tap, tap.lastX, tap.lastY, x, y);
            String word = tap.gestureText.toString();
            if (word.length() >= 2 && host != null) {
                int n = tap.gestureX.size();
                float[] xs = new float[n];
                float[] ys = new float[n];
                for (int i = 0; i < n; i++) {
                    xs[i] = tap.gestureX.get(i);
                    ys[i] = tap.gestureY.get(i);
                }
                host.onSwipe(word, xs, ys, letterCenters(),
                        rowHeight > 0f ? rowHeight : dp(48));
            }
        } else if (tap.swiped) {
            if (host != null) {
                if (tap.key != null
                        && tap.key.action == KeyboardLayout.A_SPACE) {
                    int chars = Math.round((x - tap.downX) / rowHeight);
                    if (chars == 0) chars = x >= tap.downX ? 1 : -1;
                    host.onMoveCursor(Math.max(-12, Math.min(12, chars)));
                } else {
                    host.onLang();
                }
            }
        } else if (tap.longFired) {
            String text = null;
            if (altRects != null) {
                if (altSelected >= 0 && altOutputs != null
                        && altSelected < altOutputs.length) {
                    text = altOutputs[altSelected];
                }
            } else if (tap.key.action == KeyboardLayout.A_CHAR
                    && tap.key.longOutput != null
                    && !tap.key.longOutput.isEmpty()) {
                text = tap.key.longOutput;
            }
            if (text != null && !text.isEmpty() && host != null) {
                host.onText(text);
                host.feedback(true);
            }
            if (host != null) host.onAltHide();
        } else if (!tap.backspaceDown && !tap.moved) {
            perform(tap.key);
        }

        if (wasPrimary) {
            primary = taps.isEmpty() ? null : taps.values().iterator().next();
            pressedRect = primary == null ? null : primary.rect;
            popupText = null;
            altRects = null;
            altOutputs = null;
            altLabels = null;
            altSelected = -1;
            if (primary != null) {
                long held = SystemClock.uptimeMillis() - primary.downTime;
                if (primary.key.action == KeyboardLayout.A_BACKSPACE
                        && !primary.backspaceDown) {
                    primary.backspaceDown = true;
                    if (host != null) host.onBackspace();
                    handler.postDelayed(repeat, repeatEveryMs);
                } else if (held < longPressMs) {
                    // Второй палец мог ждать дольше порога: тогда долгое
                    // нажатие уже не нужно, иначе вместо буквы вставится
                    // её верхний вариант.
                    handler.postDelayed(longPress, longPressMs - held);
                }
            }
        }
        if (taps.isEmpty() && pendingRows != null) {
            applyRows(pendingRows, pendingShift, pendingShiftLocked);
        }
        invalidate();
    }

    private boolean isPressed(KeyboardLayout.Key key) {
        for (Tap tap : taps.values()) {
            if (tap.key == key) return true;
        }
        return false;
    }

    private static boolean isGestureLetter(KeyboardLayout.Key key) {
        return key != null && key.action == KeyboardLayout.A_CHAR
                && key.output.length() == 1
                && Character.isLetter(key.output.charAt(0));
    }

    /** Собрать клавиши под отрезком пути с шагом примерно в полклавиши. */
    private void collectGesture(Tap tap, float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        float distance = (float) Math.hypot(dx, dy);
        float step = Math.max(dp(4), rowHeight * 0.16f);
        int steps = Math.max(1, (int) Math.ceil(distance / step));
        addGesturePoint(tap, x0, y0);
        for (int i = 1; i <= steps; i++) {
            float t = i / (float) steps;
            float x = x0 + dx * t;
            float y = y0 + dy * t;
            addGestureKey(tap, keyAt(x, y));
            addGesturePoint(tap, x, y);
        }
    }

    private void addGesturePoint(Tap tap, float x, float y) {
        int n = tap.gestureX.size();
        if (n >= 2000) return;
        if (n > 0) {
            float px = tap.gestureX.get(n - 1);
            float py = tap.gestureY.get(n - 1);
            if (Math.abs(px - x) < 0.01f && Math.abs(py - y) < 0.01f) return;
        }
        tap.gestureX.add(x);
        tap.gestureY.add(y);
    }

    /** Центры клавиш текущей раскладки: буква -> {x, y}. */
    private java.util.Map<Character, float[]> letterCenters() {
        java.util.Map<Character, float[]> out = new java.util.HashMap<>();
        if (getWidth() > 0 && getHeight() > 0) {
            ensureLayout(getWidth(), getHeight());
        }
        int rowsCount = Math.min(rects.length, rows.size());
        for (int r = 0; r < rowsCount; r++) {
            RectF[] line = rects[r];
            if (line == null) continue;
            List<KeyboardLayout.Key> row = rows.get(r);
            int keys = Math.min(line.length, row.size());
            for (int i = 0; i < keys; i++) {
                RectF box = line[i];
                KeyboardLayout.Key key = row.get(i);
                if (box == null || key.action != KeyboardLayout.A_CHAR
                        || key.output == null || key.output.isEmpty()) {
                    continue;
                }
                char c = key.output.charAt(0);
                if (!Character.isLetter(c)) continue;
                c = WordUtil.fold(String.valueOf(c)).charAt(0);
                if (!out.containsKey(c)) {
                    out.put(c, new float[]{
                            (box.left + box.right) / 2f,
                            (box.top + box.bottom) / 2f});
                }
            }
        }
        return out;
    }

    private void addGestureKey(Tap tap, KeyboardLayout.Key key) {
        if (!isGestureLetter(key)) return;
        char c = key.output.charAt(0);
        int n = tap.gestureText.length();
        if (n > 0 && tap.gestureText.charAt(n - 1) == c) return;
        // Длинный зигзаг («спасибо», «пожалуйста») проходит через много
        // клавиш: обрезать путь на 24 буквах нельзя, иначе словарь
        // отбрасывает правильное слово ещё до геометрии.
        if (n >= 64) return;
        tap.gestureText.append(c);
    }

    private void perform(KeyboardLayout.Key key) {
        if (host == null) return;
        switch (key.action) {
            case KeyboardLayout.A_CHAR:
                host.onText(key.output);
                break;
            case KeyboardLayout.A_SPACE:
                host.onSpace();
                break;
            case KeyboardLayout.A_ENTER:
                host.onEnter();
                break;
            case KeyboardLayout.A_SHIFT:
                host.onShift();
                break;
            case KeyboardLayout.A_LANG:
                host.onLang();
                break;
            case KeyboardLayout.A_SYMBOLS:
                host.onPage(KeyboardLayout.PAGE_SYMBOLS);
                break;
            case KeyboardLayout.A_SYMBOLS2:
                host.onPage(KeyboardLayout.PAGE_SYMBOLS2);
                break;
            case KeyboardLayout.A_SYMBOLS1:
                host.onPage(KeyboardLayout.PAGE_SYMBOLS);
                break;
            case KeyboardLayout.A_ABC:
                host.onPage(KeyboardLayout.PAGE_LETTERS);
                break;
            case KeyboardLayout.A_EMOJI:
                host.onPage(KeyboardLayout.PAGE_EMOJI);
                break;
            default:
                break;
        }
    }

    private void reset() {
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(repeat);
        taps.clear();
        primary = null;
        pressedRect = null;
        popupText = null;
        altRects = null;
        altOutputs = null;
        altLabels = null;
        altSelected = -1;
        if (host != null) host.onAltHide();
        if (pendingRows != null) {
            applyRows(pendingRows, pendingShift, pendingShiftLocked);
        }
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        if (host != null) host.onAltHide();
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(repeat);
        super.onDetachedFromWindow();
    }
}
