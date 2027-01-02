package ru.oxi.xiboard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Настройки: ключи, значения по умолчанию, границы. */
final class Prefs {

    static final String NAME = "xiboard";

    static final String THEME = "palette";
    static final String ACCENT = "accent2";
    private static final String OLD_THEME = "theme";
    static final String HEIGHT = "height";
    static final String NUMBER_ROW = "number_row";
    static final String BORDERS = "borders";
    static final String POPUP = "popup";
    static final String SOUND = "sound";
    static final String VIBRATE = "vibrate";
    static final String VIBRATE_MS = "vibrate_ms";
    static final String SUGGESTIONS = "suggestions";
    static final String SUGGESTION_COUNT = "suggestion_count";
    static final String AUTOCORRECT = "autocorrect";
    static final String AUTOCAP = "autocap";
    static final String SMART_LANG = "smart_lang";
    static final String DOUBLE_SPACE = "double_space";
    static final String SWIPE_SPACE = "swipe_space";
    static final String LEARN = "learn";
    static final String LANG = "lang";
    static final String LANGS = "langs";
    static final String LAYOUTS_REV = "layouts_rev";
    static final String HAND = "hand";
    static final String HAND_WIDTH = "hand_width";
    static final String CLIPBOARD = "clipboard";
    static final String SCREENSHOTS = "screenshots";
    static final String SCREENSHOTS_BOOT = "screenshots_boot";
    static final String CLIP_ITEMS = "clip_items";
    static final String CLIP_CHARS = "clip_chars";
    static final String CLIP_DAYS = "clip_days";
    static final String STRIP_LANG = "strip_lang";
    static final String STRIP_EMOJI = "strip_emoji";
    static final String STRIP_CLIP = "strip_clip";
    static final String STRIP_MIC = "strip_mic";
    static final String STRIP_SETTINGS = "strip_settings";
    static final String GAP_X = "gap_x";
    static final String GAP_Y = "gap_y";
    static final String PAD_X = "pad_x";
    static final String PAD_Y = "pad_y";
    static final String RADIUS = "radius";
    static final String TEXT_SCALE = "text_scale";
    static final String STRIP_HEIGHT = "strip_height";
    static final String SUGGESTION_SIZE = "suggestion_size";
    static final String FONT = "font";
    static final String LONG_PRESS = "long_press";
    static final String REPEAT_DELAY = "repeat_delay";
    static final String REPEAT_EVERY = "repeat_every";
    static final String SWIPE_THRESHOLD = "swipe_threshold";
    static final String GESTURE = "gesture";
    static final String EMOJI_RECENT = "emoji_recent";
    static final String SHIFT_LOCK = "shift_lock";
    static final String VOICE_CONTINUOUS = "voice_continuous";
    static final String FLOAT = "float_mode";
    static final String FLOAT_W = "float_w";
    static final String FLOAT_H = "float_h";
    static final String FLOAT_X = "float_x";
    static final String FLOAT_Y = "float_y";

    static final int HEIGHT_MIN = 44;
    static final int HEIGHT_MAX = 78;
    static final int VIBRATE_MIN = 8;
    static final int VIBRATE_MAX = 36;
    static final int GAP_MIN = 0;
    static final int GAP_MAX = 12;
    static final int PAD_MIN = 0;
    static final int PAD_MAX = 16;
    static final int RADIUS_MIN = 0;
    static final int RADIUS_MAX = 20;
    static final int TEXT_MIN = 60;
    static final int TEXT_MAX = 160;
    static final int STRIP_HEIGHT_MIN = 28;
    static final int STRIP_HEIGHT_MAX = 72;
    static final int SUGGESTION_SIZE_MIN = 10;
    static final int SUGGESTION_SIZE_MAX = 24;
    static final int LONG_PRESS_MIN = 200;
    static final int LONG_PRESS_MAX = 900;
    static final int REPEAT_DELAY_MIN = 150;
    static final int REPEAT_DELAY_MAX = 800;
    static final int REPEAT_EVERY_MIN = 25;
    static final int REPEAT_EVERY_MAX = 160;
    static final int SWIPE_MIN = 24;
    static final int SWIPE_MAX = 90;
    static final int FLOAT_W_MIN = 55;
    static final int FLOAT_W_MAX = 100;
    static final int FLOAT_H_MIN = 70;
    static final int FLOAT_H_MAX = 140;
    static final int FLOAT_W_DEFAULT = 82;
    static final int FLOAT_H_DEFAULT = 100;
    static final int FLOAT_X_DEFAULT = 500;
    static final int FLOAT_Y_DEFAULT = 1000;

    /** Порядок совпадает с Theme.withOverrides. */
    static final String[] COLOR_KEYS = {
            "color_bg", "color_key", "color_key_pressed", "color_special",
            "color_special_pressed", "color_border", "color_text",
            "color_muted", "color_strip", "color_accent",
            "color_green", "color_amber", "color_red"
    };
    static final String[] COLOR_NAMES = {
            "Фон", "Клавиша", "Нажатая клавиша", "Служебная клавиша",
            "Нажатая служебная", "Рамка", "Текст", "Вторичный текст",
            "Полоса", "Акцент", "Успех", "Предупреждение", "Ошибка"
    };
    static final int COLOR_COUNT = COLOR_KEYS.length;

    /** Всё оформление клавиатуры одним объектом. */
    static final class Look {
        int height;
        int gapX, gapY, padX, padY, radius;
        int textScale, stripHeight, font;
        int longPressMs, repeatDelayMs, repeatEveryMs, swipeThresholdDp;
        boolean borders, popup, swipeSpace, gesture;
        boolean shiftLock;

        /** Копия оформления с высотой рядов и полосы, умноженной на percent/100. */
        Look scaledHeight(int percent) {
            if (percent == 100) return this;
            Look l = new Look();
            l.height = Math.max(30, Math.round(height * percent / 100f));
            l.gapX = gapX;
            l.gapY = gapY;
            l.padX = padX;
            l.padY = padY;
            l.radius = radius;
            l.textScale = textScale;
            l.stripHeight = Math.max(22, Math.min(84,
                    Math.round(stripHeight * percent / 100f)));
            l.font = font;
            l.longPressMs = longPressMs;
            l.repeatDelayMs = repeatDelayMs;
            l.repeatEveryMs = repeatEveryMs;
            l.swipeThresholdDp = swipeThresholdDp;
            l.borders = borders;
            l.popup = popup;
            l.swipeSpace = swipeSpace;
            l.gesture = gesture;
            l.shiftLock = shiftLock;
            return l;
        }
    }

    private Prefs() {
    }

    static SharedPreferences of(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    /** Выбранный режим: 0 — как в системе, 1..6 — палитры. */
    static int themeMode(Context c) {
        SharedPreferences p = of(c);
        if (!p.contains(THEME)) {
            int old = p.getInt(OLD_THEME, Theme.DEFAULT);
            int mapped;
            if (old == 0) mapped = Theme.BLACK;
            else if (old == 2) mapped = Theme.LIGHT;
            else mapped = Theme.DARK;
            p.edit().putInt(THEME, mapped).apply();
            return mapped;
        }
        return clamp(p.getInt(THEME, Theme.DEFAULT), 0, Theme.NAMES.length - 1);
    }

    /** Разрешённая палитра: для «как в системе» учитывает ночной режим. */
    static int theme(Context c) {
        return Theme.resolve(themeMode(c), Theme.night(c));
    }

    static int accent(Context c) {
        return clamp(of(c).getInt(ACCENT, 0), 0, Theme.ACCENT_NAMES.length - 1);
    }

    static int height(Context c) {
        return clamp(of(c).getInt(HEIGHT, 58), HEIGHT_MIN, HEIGHT_MAX);
    }

    static int vibrateMs(Context c) {
        return clamp(of(c).getInt(VIBRATE_MS, 16), VIBRATE_MIN, VIBRATE_MAX);
    }

    static int suggestionCount(Context c) {
        return clamp(of(c).getInt(SUGGESTION_COUNT, 3), 3, 5);
    }

    /** Сколько обычных копий держать. 0 — без ограничения. */
    static int clipItems(Context c) {
        return Math.max(0, of(c).getInt(CLIP_ITEMS, 60));
    }

    /** Общий размер текста истории в символах. 0 — без ограничения. */
    static int clipChars(Context c) {
        return Math.max(0, of(c).getInt(CLIP_CHARS, 200_000));
    }

    /** Срок хранения обычных копий в днях. 0 — без ограничения. */
    static int clipDays(Context c) {
        return Math.max(0, of(c).getInt(CLIP_DAYS, 0));
    }

    static int gapX(Context c) {
        return clamp(of(c).getInt(GAP_X, 2), GAP_MIN, GAP_MAX);
    }

    static int gapY(Context c) {
        return clamp(of(c).getInt(GAP_Y, 3), GAP_MIN, GAP_MAX + 4);
    }

    static int padX(Context c) {
        return clamp(of(c).getInt(PAD_X, 2), PAD_MIN, PAD_MAX);
    }

    static int padY(Context c) {
        return clamp(of(c).getInt(PAD_Y, 2), PAD_MIN, PAD_MAX);
    }

    static int radius(Context c) {
        return clamp(of(c).getInt(RADIUS, 0), RADIUS_MIN, RADIUS_MAX); // OxiEcosystem: No-round default
    }

    static int textScale(Context c) {
        return clamp(of(c).getInt(TEXT_SCALE, 100), TEXT_MIN, TEXT_MAX);
    }

    static int stripHeight(Context c) {
        return clamp(of(c).getInt(STRIP_HEIGHT, 44),
                STRIP_HEIGHT_MIN, STRIP_HEIGHT_MAX);
    }

    static int suggestionSize(Context c) {
        return clamp(of(c).getInt(SUGGESTION_SIZE, 15),
                SUGGESTION_SIZE_MIN, SUGGESTION_SIZE_MAX);
    }

    static int font(Context c) {
        return clamp(of(c).getInt(FONT, 0), 0, 3);
    }

    static int longPressMs(Context c) {
        return clamp(of(c).getInt(LONG_PRESS, 360),
                LONG_PRESS_MIN, LONG_PRESS_MAX);
    }

    static int repeatDelayMs(Context c) {
        return clamp(of(c).getInt(REPEAT_DELAY, 380),
                REPEAT_DELAY_MIN, REPEAT_DELAY_MAX);
    }

    static int repeatEveryMs(Context c) {
        return clamp(of(c).getInt(REPEAT_EVERY, 55),
                REPEAT_EVERY_MIN, REPEAT_EVERY_MAX);
    }

    static int swipeThresholdDp(Context c) {
        return clamp(of(c).getInt(SWIPE_THRESHOLD, 48), SWIPE_MIN, SWIPE_MAX);
    }

    static boolean floating(Context c) {
        return b(c, FLOAT, false);
    }

    static int floatWidth(Context c) {
        return clamp(of(c).getInt(FLOAT_W, FLOAT_W_DEFAULT), FLOAT_W_MIN, FLOAT_W_MAX);
    }

    static int floatHeight(Context c) {
        return clamp(of(c).getInt(FLOAT_H, FLOAT_H_DEFAULT), FLOAT_H_MIN, FLOAT_H_MAX);
    }

    /** Позиция панели по горизонтали: 0..1000 от левого до правого края. */
    static int floatX(Context c) {
        return clamp(of(c).getInt(FLOAT_X, FLOAT_X_DEFAULT), 0, 1000);
    }

    /** Позиция панели по вертикали: 0..1000 от верха до низа экрана. */
    static int floatY(Context c) {
        return clamp(of(c).getInt(FLOAT_Y, FLOAT_Y_DEFAULT), 0, 1000);
    }

    static Look look(Context c) {
        Look l = new Look();
        l.height = height(c);
        l.gapX = gapX(c);
        l.gapY = gapY(c);
        l.padX = padX(c);
        l.padY = padY(c);
        l.radius = radius(c);
        l.textScale = textScale(c);
        l.stripHeight = stripHeight(c);
        l.font = font(c);
        l.longPressMs = longPressMs(c);
        l.repeatDelayMs = repeatDelayMs(c);
        l.repeatEveryMs = repeatEveryMs(c);
        l.swipeThresholdDp = swipeThresholdDp(c);
        l.borders = b(c, BORDERS, true);
        l.popup = b(c, POPUP, true);
        l.swipeSpace = b(c, SWIPE_SPACE, true);
        l.gesture = b(c, GESTURE, true);
        l.shiftLock = b(c, SHIFT_LOCK, true);
        return l;
    }

    /** -1 — цвет не переопределён, берётся из палитры. */
    static int colorOverride(Context c, int index) {
        if (index < 0 || index >= COLOR_KEYS.length) return -1;
        return of(c).getInt(COLOR_KEYS[index], -1);
    }

    static int[] colorOverrides(Context c) {
        int[] out = new int[COLOR_KEYS.length];
        for (int i = 0; i < out.length; i++) out[i] = colorOverride(c, i);
        return out;
    }

    static Theme themeFor(Context c, int mode, int accentIndex) {
        return Theme.withOverrides(
                Theme.of(mode, accentIndex, Theme.night(c)),
                colorOverrides(c));
    }

    static Theme uiTheme(Context c) {
        return themeFor(c, themeMode(c), accent(c));
    }

    /** 0 — обычная, 1 — левая рука, 2 — правая. */
    static int hand(Context c) {
        return clamp(of(c).getInt(HAND, 0), 0, 2);
    }

    static int handWidth(Context c) {
        return clamp(of(c).getInt(HAND_WIDTH, 85), 65, 100);
    }

    static boolean b(Context c, String key, boolean def) {
        return of(c).getBoolean(key, def);
    }

    static String lang(Context c) {
        String s = of(c).getString(LANG, "ru");
        return s == null || s.trim().isEmpty() ? "ru" : s;
    }

    /** Включённые раскладки: по ним идёт переключение клавишей языка. */
    static List<String> enabledLangs(Context c) {
        String raw = of(c).getString(LANGS, "ru,en");
        List<String> all = KeyboardLayout.letterIds();
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (String part : raw.split(",")) {
                String id = part.trim();
                if (!id.isEmpty() && all.contains(id) && !out.contains(id)) {
                    out.add(id);
                }
            }
        }
        if (out.isEmpty()) out.add("ru");
        return out;
    }

    static void setEnabledLangs(Context c, List<String> ids) {
        List<String> all = KeyboardLayout.letterIds();
        List<String> out = new ArrayList<>();
        if (ids != null) {
            for (String id : ids) {
                if (id != null && all.contains(id) && !out.contains(id)) out.add(id);
            }
        }
        if (out.isEmpty()) out.add("ru");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) b.append(',');
            b.append(out.get(i));
        }
        of(c).edit().putString(LANGS, b.toString()).apply();
    }

    static void enableLang(Context c, String id) {
        List<String> ids = enabledLangs(c);
        if (!ids.contains(id)) {
            ids.add(id);
            setEnabledLangs(c, ids);
        }
    }

    static void disableLang(Context c, String id) {
        List<String> ids = enabledLangs(c);
        if (ids.size() <= 1) return;
        if (ids.remove(id)) setEnabledLangs(c, ids);
    }

    /** Текущая включённая раскладка; если сохранённая выключена — первая. */
    static String activeLang(Context c) {
        List<String> ids = enabledLangs(c);
        String current = lang(c);
        return ids.contains(current) ? current : ids.get(0);
    }

    /** Выбор языка; выключенная раскладка автоматически включается. */
    static void setLang(Context c, String id) {
        if (id == null || id.trim().isEmpty()) return;
        enableLang(c, id);
        of(c).edit().putString(LANG, id).apply();
    }

    static Theme theme(Context c, int theme, int accent) {
        return Theme.of(theme, accent, Theme.night(c));
    }

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
