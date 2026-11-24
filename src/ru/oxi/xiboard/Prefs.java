package ru.oxi.xiboard;

import android.content.Context;
import android.content.SharedPreferences;

/** Настройки: ключи, значения по умолчанию, границы. */
final class Prefs {

    static final String NAME = "xiboard";

    static final String THEME = "theme";
    static final String ACCENT = "accent";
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
    static final String DOUBLE_SPACE = "double_space";
    static final String SWIPE_SPACE = "swipe_space";
    static final String LEARN = "learn";
    static final String LANG = "lang";

    static final int HEIGHT_MIN = 42;
    static final int HEIGHT_MAX = 72;
    static final int VIBRATE_MIN = 8;
    static final int VIBRATE_MAX = 36;

    private Prefs() {
    }

    static SharedPreferences of(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static int theme(Context c) {
        return clamp(of(c).getInt(THEME, 0), 0, Theme.NAMES.length - 1);
    }

    static int accent(Context c) {
        return clamp(of(c).getInt(ACCENT, 0), 0, Theme.ACCENT_NAMES.length - 1);
    }

    static int height(Context c) {
        return clamp(of(c).getInt(HEIGHT, 54), HEIGHT_MIN, HEIGHT_MAX);
    }

    static int vibrateMs(Context c) {
        return clamp(of(c).getInt(VIBRATE_MS, 16), VIBRATE_MIN, VIBRATE_MAX);
    }

    static int suggestionCount(Context c) {
        return clamp(of(c).getInt(SUGGESTION_COUNT, 3), 3, 5);
    }

    static boolean b(Context c, String key, boolean def) {
        return of(c).getBoolean(key, def);
    }

    static String lang(Context c) {
        String s = of(c).getString(LANG, "ru");
        return "en".equals(s) ? "en" : "ru";
    }

    static Theme theme(Context c, int theme, int accent) {
        return Theme.of(theme, accent);
    }

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
