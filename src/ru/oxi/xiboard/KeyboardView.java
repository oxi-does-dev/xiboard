package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Клавиатура на Canvas: отрисовка и обработка касаний. */
final class KeyboardView extends View {

    interface Host {
        void onText(String text);
        void onBackspace();
        void onSpace();
        void onEnter();
        void onShift();
        void onShiftLong();
        void onLang();
        void onPage(int page);
        void feedback(boolean longPress);
    }

    private static final long LONG_PRESS_MS = 360;
    private static final long REPEAT_DELAY_MS = 380;
    private static final long REPEAT_EVERY_MS = 55;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();
    private final Typeface serif;

    private List<List<KeyboardLayout.Key>> rows = new ArrayList<>();
    private RectF[][] rects = new RectF[0][];
    private int layoutW = -1, layoutH = -1;
    private float layoutRowHeight = -1;
    private List<List<KeyboardLayout.Key>> layoutRows;
    private Theme theme;
    private Host host;

    private float rowHeight;
    private float baseRowHeight;
    private float gapX, gapY, padX, padY, radius;
    private boolean borders = true;
    private boolean popup = true;
    private boolean swipeSpace = true;
    private boolean shiftActive;

    private KeyboardLayout.Key pressed;
    private RectF pressedRect;
    private String popupText;
    private boolean longFired;
    private boolean swiped;
    private boolean backspaceDown;
    private float downX, downY;
    private float swipeThreshold;

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            if (pressed == null || host == null) return;
            if (pressed.action == KeyboardLayout.A_SHIFT) {
                longFired = true;
                host.onShiftLong();
                host.feedback(true);
                invalidate();
                return;
            }
            if (pressed.longOutput != null && !pressed.longOutput.isEmpty()) {
                longFired = true;
                popupText = pressed.longLabel == null
                        ? pressed.longOutput : pressed.longLabel;
                host.onText(pressed.longOutput);
                host.feedback(true);
                invalidate();
            }
        }
    };

    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            if (pressed == null || host == null) return;
            if (pressed.action != KeyboardLayout.A_BACKSPACE || longFired) return;
            host.onBackspace();
            handler.postDelayed(this, REPEAT_EVERY_MS);
        }
    };

    KeyboardView(Context context) {
        super(context);
        setFocusable(false);
        setFocusableInTouchMode(false);
        serif = context.getResources().getFont(R.font.serif_regular);
        paint.setTypeface(serif);
        paint.setTextAlign(Paint.Align.CENTER);
        swipeThreshold = dp(48);
        radius = dp(4);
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

    void configure(Theme theme, int rowHeightDp, boolean borders,
                   boolean popup, boolean swipeSpace) {
        this.theme = theme;
        this.baseRowHeight = dp(rowHeightDp);
        this.rowHeight = baseRowHeight;
        this.borders = borders;
        this.popup = popup;
        this.swipeSpace = swipeSpace;
        requestLayout();
        invalidate();
    }

    void setRows(List<List<KeyboardLayout.Key>> rows, boolean shiftActive) {
        this.rows = rows == null ? new ArrayList<List<KeyboardLayout.Key>>() : rows;
        this.shiftActive = shiftActive;
        this.pressed = null;
        this.pressedRect = null;
        this.popupText = null;
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(repeat);
        requestLayout();
        invalidate();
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
        // поджимаем ряды под доступную высоту, но не ниже 30 dp.
        int mode = MeasureSpec.getMode(heightSpec);
        int available = MeasureSpec.getSize(heightSpec);
        if (mode != MeasureSpec.UNSPECIFIED && available > 0 && h > available) {
            float fit = (available - 2 * padY - (n - 1) * gapY) / n;
            rh = Math.max(dp(30), fit);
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
        boolean down = k == pressed;

        int fill;
        if (accent) {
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

        if (k.icon == KeyboardLayout.ICON_EMOJI) {
            drawSmiley(canvas, r, accent ? theme.onAccent : theme.text);
            return;
        }

        String label = k.label;
        if (label.isEmpty()) return;

        boolean emoji = label.length() >= 2
                && Character.isHighSurrogate(label.charAt(0));
        paint.setTypeface(emoji ? Typeface.DEFAULT : serif);

        int color;
        if (accent) color = theme.outlineAccent ? theme.accent : theme.onAccent;
        else if (k.action == KeyboardLayout.A_SPACE) color = theme.muted;
        else color = theme.text;
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);

        float size = rowHeight * (emoji ? 0.46f
                : label.length() == 1 ? 0.60f
                : label.length() == 2 ? 0.42f : 0.30f);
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
        paint.setTypeface(serif);
    }

    private void drawSmiley(Canvas canvas, RectF r, int color) {
        float cx = r.centerX(), cy = r.centerY();
        float rad = Math.min(r.height() * 0.24f, r.width() * 0.22f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.6f));
        paint.setColor(color);
        canvas.drawCircle(cx, cy, rad, paint);
        paint.setStyle(Paint.Style.FILL);
        float eye = Math.max(dp(1.2f), rad * 0.12f);
        canvas.drawCircle(cx - rad * 0.36f, cy - rad * 0.24f, eye, paint);
        canvas.drawCircle(cx + rad * 0.36f, cy - rad * 0.24f, eye, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.4f));
        RectF mouth = new RectF(cx - rad * 0.46f, cy - rad * 0.05f,
                cx + rad * 0.46f, cy + rad * 0.56f);
        canvas.drawArc(mouth, 15, 150, false, paint);
    }

    private void drawPopup(Canvas canvas) {
        if (!popup || popupText == null || pressedRect == null || theme == null) return;
        float h = rowHeight * 1.30f;
        float w = Math.max(pressedRect.width(), rowHeight * 1.10f);
        float cx = pressedRect.centerX();
        float left = cx - w / 2f;
        if (left < padX) left = padX;
        if (left + w > getWidth() - padX) left = getWidth() - padX - w;
        float top = pressedRect.top - h - dp(6);
        if (top < 0) top = pressedRect.bottom + dp(6);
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
        paint.setTypeface(emoji ? Typeface.DEFAULT : serif);
        float size = emoji ? rowHeight * 0.62f
                : popupText.length() == 1 ? rowHeight * 0.62f : rowHeight * 0.34f;
        paint.setTextSize(size);
        Paint.FontMetrics fm = paint.getFontMetrics();
        canvas.drawText(popupText, box.centerX(),
                box.centerY() - (fm.ascent + fm.descent) / 2f, paint);
        paint.setTypeface(serif);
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
                KeyboardLayout.Key key = keyAt(e.getX(), e.getY());
                if (key == null) return false;
                pressed = key;
                pressedRect = rectOf(key);
                popupText = popup && key.icon == KeyboardLayout.ICON_NONE
                        && key.action == KeyboardLayout.A_CHAR ? key.label : null;
                longFired = false;
                swiped = false;
                backspaceDown = false;
                downX = e.getX();
                downY = e.getY();
                if (host != null) host.feedback(false);
                if (key.action == KeyboardLayout.A_BACKSPACE) {
                    backspaceDown = true;
                    if (host != null) host.onBackspace();
                    handler.postDelayed(repeat, REPEAT_DELAY_MS);
                } else {
                    handler.postDelayed(longPress, LONG_PRESS_MS);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (pressed == null) return true;
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (swipeSpace && pressed.action == KeyboardLayout.A_SPACE
                        && Math.abs(dx) > swipeThreshold && Math.abs(dx) > Math.abs(dy)) {
                    if (!swiped) {
                        swiped = true;
                        popupText = null;
                        handler.removeCallbacks(longPress);
                        invalidate();
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (pressed == null) return true;
                handler.removeCallbacks(longPress);
                handler.removeCallbacks(repeat);
                if (swiped) {
                    if (host != null) host.onLang();
                } else if (!longFired && !backspaceDown) {
                    perform(pressed);
                }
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
        pressed = null;
        pressedRect = null;
        popupText = null;
        longFired = false;
        swiped = false;
        backspaceDown = false;
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(repeat);
        super.onDetachedFromWindow();
    }
}
