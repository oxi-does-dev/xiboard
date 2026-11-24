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
    static final String DOUBLE_SPACE = "double_space";
    static final String SWIPE_SPACE = "swipe_space";
    static final String LEARN = "learn";
    static final String LANG = "lang";
    static final String LANGS = "langs";

    static final int HEIGHT_MIN = 44;
    static final int HEIGHT_MAX = 78;
    static final int VIBRATE_MIN = 8;
    static final int VIBRATE_MAX = 36;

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
