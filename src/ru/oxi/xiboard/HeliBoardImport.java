package ru.oxi.xiboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Перенос настроек и своих раскладок из резервной копии HeliBoard.
 * HeliBoard кладёт в ZIP preferences.json и layouts/custom.*.
 */
final class HeliBoardImport {

    static final class Result {
        int settings;
        int layouts;
        int languages;
        boolean sawBackup;
        private PrefsFromHeli prefs;
        private final List<KeyboardLayout.Custom> customs = new ArrayList<>();
        final List<String> skipped = new ArrayList<>();

        void apply(Context ctx, LayoutStore store) {
            if (prefs != null) {
                settings = applyPreferences(ctx, prefs);
                languages = applyLanguages(ctx, prefs);
            }
            for (KeyboardLayout.Custom custom : customs) {
                if (store.save(custom) != null) {
                    layouts++;
                } else {
                    skipped.add("раскладка " + custom.name);
                }
            }
        }

        String summary() {
            if (!sawBackup) return "это не резервная копия HeliBoard";
            StringBuilder b = new StringBuilder("HeliBoard: ");
            b.append("настроек ").append(settings);
            b.append(", раскладок ").append(layouts);
            if (languages > 0) b.append(", языков ").append(languages);
            if (!skipped.isEmpty()) {
                b.append(". Не перенесено: ");
                for (int i = 0; i < skipped.size(); i++) {
                    if (i > 0) b.append(", ");
                    b.append(skipped.get(i));
                }
            }
            return b.toString();
        }
    }

    private HeliBoardImport() {
    }

    static Result importBackup(Context ctx, Uri uri) {
        Result result = new Result();
        try {
            InputStream raw = ctx.getContentResolver().openInputStream(uri);
            if (raw == null) return result;
            ZipInputStream zip = new ZipInputStream(raw);
            try {
                ZipEntry entry;
                int customIndex = 0;
                while ((entry = zip.getNextEntry()) != null) {
                    String name = entry.getName().replace('\\', '/');
                    if (entry.isDirectory()) continue;

                    if (name.equals("preferences.json")
                            || name.endsWith("/preferences.json")) {
                        String text = readText(zip, 512 * 1024);
                        if (text != null) {
                            PrefsFromHeli hb = parsePreferences(text);
                            result.sawBackup = true;
                            result.prefs = hb;
                        }
                    } else if (name.startsWith("layouts/custom.")
                            || name.contains("/layouts/custom.")) {
                        String text = readText(zip, 512 * 1024);
                        if (text == null) continue;
                        customIndex++;
                        String fileName = name.substring(name.lastIndexOf('/') + 1);
                        String id = "heli_"
                                + Integer.toHexString(name.hashCode());
                        String display = layoutName(fileName);
                        if (display.isEmpty()) {
                            display = "HeliBoard " + customIndex;
                        }
                        KeyboardLayout.Custom custom =
                                parseLayout(text, id, display);
                        if (custom == null) {
                            result.skipped.add("раскладка " + display);
                            continue;
                        }
                        result.sawBackup = true;
                        result.customs.add(custom);
                    } else if (name.startsWith("UserHistoryDictionary")
                            || name.contains("/UserHistoryDictionary")) {
                        // Изученные слова HeliBoard хранит в двоичном словаре.
                        // Их нельзя прочитать без формата BinaryDictionary.
                        result.sawBackup = true;
                        if (!result.skipped.contains("выученные слова")) {
                            result.skipped.add("выученные слова");
                        }
                    } else if (name.equals("heliboard.db")
                            || name.endsWith("/heliboard.db")) {
                        result.sawBackup = true;
                        if (!result.skipped.contains("буфер обмена")) {
                            result.skipped.add("буфер обмена");
                        }
                    } else if (name.startsWith("custom_font")
                            || name.startsWith("custom_background_image")) {
                        result.sawBackup = true;
                        if (!result.skipped.contains("шрифт и фон")) {
                            result.skipped.add("шрифт и фон");
                        }
                    }
                    zip.closeEntry();
                }
            } finally {
                zip.close();
            }
            raw.close();
        } catch (Exception e) {
            // Частичный импорт лучше, чем ничего: возвращаем то, что успели.
        }
        return result;
    }

    // --- preferences.json -------------------------------------------------

    private static final class PrefsFromHeli {
        final Map<String, Boolean> bools = new LinkedHashMap<>();
        final Map<String, Integer> ints = new LinkedHashMap<>();
        final Map<String, Long> longs = new LinkedHashMap<>();
        final Map<String, Float> floats = new LinkedHashMap<>();
        final Map<String, String> strings = new LinkedHashMap<>();
        final Map<String, Set<String>> sets = new LinkedHashMap<>();
    }

    private static PrefsFromHeli parsePreferences(String text) {
        PrefsFromHeli out = new PrefsFromHeli();
        String[] lines = text.replace("\r\n", "\n").split("\n");
        for (int i = 0; i < lines.length; i++) {
            String kind = lines[i].trim();
            if (kind.isEmpty()) continue;
            if (i + 1 >= lines.length) break;
            String json = lines[++i].trim();
            if (json.isEmpty()) continue;
            try {
                JSONObject o = new JSONObject(json);
                if (kind.equals("boolean settings")) {
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        out.bools.put(key, o.optBoolean(key));
                    }
                } else if (kind.equals("int settings")) {
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        out.ints.put(key, o.optInt(key));
                    }
                } else if (kind.equals("long settings")) {
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        out.longs.put(key, o.optLong(key));
                    }
                } else if (kind.equals("float settings")) {
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        out.floats.put(key, (float) o.optDouble(key));
                    }
                } else if (kind.equals("string settings")) {
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        out.strings.put(key, o.optString(key));
                    }
                } else if (kind.equals("string set settings")) {
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        JSONArray a = o.optJSONArray(key);
                        if (a == null) continue;
                        Set<String> values = new LinkedHashSet<>();
                        for (int j = 0; j < a.length(); j++) {
                            values.add(a.optString(j));
                        }
                        out.sets.put(key, values);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    private static int applyPreferences(Context ctx, PrefsFromHeli hb) {
        SharedPreferences.Editor e = Prefs.of(ctx).edit();
        int changed = 0;

        Boolean b = first(hb.bools, "show_number_row");
        if (b != null) {
            e.putBoolean(Prefs.NUMBER_ROW, b);
            changed++;
        }
        b = first(hb.bools, "popup_on");
        if (b != null) {
            e.putBoolean(Prefs.POPUP, b);
            changed++;
        }
        b = first(hb.bools, "sound_on");
        if (b != null) {
            e.putBoolean(Prefs.SOUND, b);
            changed++;
        }
        b = first(hb.bools, "vibrate_on");
        if (b != null) {
            e.putBoolean(Prefs.VIBRATE, b);
            changed++;
        }
        b = first(hb.bools, "auto_cap");
        if (b != null) {
            e.putBoolean(Prefs.AUTOCAP, b);
            changed++;
        }
        b = first(hb.bools, "use_double_space_period");
        if (b != null) {
            e.putBoolean(Prefs.DOUBLE_SPACE, b);
            changed++;
        }
        b = first(hb.bools, "show_suggestions");
        if (b != null) {
            e.putBoolean(Prefs.SUGGESTIONS, b);
            changed++;
        }
        b = first(hb.bools, "auto_correction");
        if (b != null) {
            e.putBoolean(Prefs.AUTOCORRECT, b);
            changed++;
        }
        b = first(hb.bools, "use_personalized_dicts");
        if (b != null) {
            e.putBoolean(Prefs.LEARN, b);
            changed++;
        }
        b = first(hb.bools, "theme_key_borders");
        if (b != null) {
            e.putBoolean(Prefs.BORDERS, b);
            changed++;
        }

        Integer vibrate = first(hb.ints, "vibration_duration_settings");
        if (vibrate != null) {
            e.putInt(Prefs.VIBRATE_MS,
                    Prefs.clamp(vibrate, Prefs.VIBRATE_MIN, Prefs.VIBRATE_MAX));
            changed++;
        }

        Float scale = null;
        String heightKey = null;
        for (String key : hb.floats.keySet()) {
            if (!key.startsWith("keyboard_height_scale_")) continue;
            // Портретная ориентация без складки: keyboard_height_scale_0_0.
            if (heightKey == null || key.equals("keyboard_height_scale_0_0")) {
                heightKey = key;
                scale = hb.floats.get(key);
            }
        }
        if (scale != null && scale > 0f) {
            int dp = Math.round(58f * scale);
            e.putInt(Prefs.HEIGHT, Prefs.clamp(dp, Prefs.HEIGHT_MIN,
                    Prefs.HEIGHT_MAX));
            changed++;
        }

        String theme = first(hb.strings, "theme_colors");
        if (theme != null) {
            int mode = themeMode(theme);
            if (mode >= 0) {
                e.putInt(Prefs.THEME, mode);
                changed++;
            }
        }

        e.apply();
        return changed;
    }

    private static int themeMode(String theme) {
        String t = theme.toLowerCase(Locale.ROOT);
        if (t.equals("dynamic") || t.equals("auto")) return Theme.AUTO;
        if (t.equals("light") || t.equals("holo_white")) return Theme.LIGHT;
        if (t.equals("dark")) return Theme.DARK;
        if (t.equals("darker") || t.equals("black")) return Theme.BLACK;
        if (t.equals("ocean") || t.equals("blue_gray")
                || t.equals("indigo") || t.equals("violette")) {
            return Theme.NORD;
        }
        if (t.equals("cloudy") || t.equals("pink")) return Theme.CATPPUCCIN;
        if (t.equals("forest") || t.equals("brown")
                || t.equals("chocolate") || t.equals("sand")) {
            return Theme.GRUVBOX;
        }
        return -1;
    }

    // --- языки ------------------------------------------------------------

    private static int applyLanguages(Context ctx, PrefsFromHeli hb) {
        Set<String> enabled = new LinkedHashSet<>();
        collectLanguages(hb.strings.get("enabled_subtypes"), enabled);
        collectLanguages(hb.strings.get("additional_subtypes"), enabled);
        if (enabled.isEmpty()) return 0;

        List<String> ids = new ArrayList<>(enabled);
        Prefs.setEnabledLangs(ctx, ids);

        String selected = hb.strings.get("selected_subtype");
        String active = mapLanguage(selected == null ? "" : selected);
        if (active != null) Prefs.setLang(ctx, active);
        return ids.size();
    }

    private static void collectLanguages(String raw, Set<String> out) {
        if (raw == null || raw.trim().isEmpty()) return;
        for (String part : raw.split(";")) {
            String locale = part;
            int cut = locale.indexOf('\u00A7');
            if (cut < 0) cut = locale.indexOf('|');
            if (cut >= 0) locale = locale.substring(0, cut);
            locale = locale.trim();
            if (locale.isEmpty()) continue;
            String id = mapLanguage(locale);
            if (id != null) out.add(id);
        }
    }

    private static String mapLanguage(String localeTag) {
        String tag = localeTag == null ? "" : localeTag.trim();
        if (tag.isEmpty()) return null;
        int cut = tag.indexOf('\u00A7');
        if (cut < 0) cut = tag.indexOf('|');
        if (cut >= 0) tag = tag.substring(0, cut);
        Locale want;
        try {
            want = Locale.forLanguageTag(tag.replace('_', '-'));
        } catch (Exception e) {
            return null;
        }
        String lang = want.getLanguage();
        if (lang.isEmpty()) return null;

        String best = null;
        int bestScore = -1;
        for (String id : KeyboardLayout.letterIds()) {
            if (id.startsWith("custom:")) continue;
            Locale have;
            try {
                have = Locale.forLanguageTag(
                        KeyboardLayout.locale(id).replace('_', '-'));
            } catch (Exception e) {
                continue;
            }
            if (!have.getLanguage().equals(lang)) continue;
            int score = 1;
            if (!want.getCountry().isEmpty()
                    && want.getCountry().equals(have.getCountry())) {
                score += 3;
            }
            if (id.equals(lang)) score += 2;
            if (score > bestScore) {
                best = id;
                bestScore = score;
            }
        }
        return best;
    }

    // --- раскладки --------------------------------------------------------

    private static String layoutName(String fileName) {
        // custom.<locale>.<base36>. или custom.<base36>.
        String name = fileName;
        if (name.startsWith("custom.")) name = name.substring("custom.".length());
        if (name.endsWith(".json")) name = name.substring(0, name.length() - 5);
        if (name.endsWith(".")) name = name.substring(0, name.length() - 1);
        String last = name;
        int dot = name.lastIndexOf('.');
        if (dot >= 0) last = name.substring(dot + 1);
        try {
            byte[] bytes = new BigInteger(last, 36).toByteArray();
            String decoded = new String(bytes, StandardCharsets.UTF_8).trim();
            if (!decoded.isEmpty()) return decoded;
        } catch (Exception ignored) {
        }
        return "";
    }

    private static KeyboardLayout.Custom parseLayout(String text, String id,
                                                     String name) {
        String t = text.replace("\r\n", "\n").replace('\r', '\n');
        if (t.startsWith("\uFEFF")) t = t.substring(1);
        String trimmed = t.trim();
        if (trimmed.startsWith("[") || trimmed.startsWith("//")) {
            KeyboardLayout.Custom json = parseJsonLayout(trimmed, id, name);
            if (json != null) return json;
        }
        return parseSimpleLayout(t, id, name);
    }

    private static KeyboardLayout.Custom parseSimpleLayout(String text, String id,
                                                           String name) {
        List<List<KeyboardLayout.Key>> rows = new ArrayList<>();
        String[] blocks = text.split("\\n\\s*\\n");
        for (String block : blocks) {
            List<KeyboardLayout.Key> row = new ArrayList<>();
            String[] lines = block.split("\n");
            for (String line : lines) {
                String key = line.trim();
                if (key.isEmpty() || key.startsWith("//")) continue;
                String[] parts = key.split("\\s+");
                if (parts.length == 0 || parts[0].isEmpty()) continue;
                String label = parts[0];
                String longLabel = parts.length > 1 ? parts[1] : null;
                int action = actionOf(label);
                String output = action == KeyboardLayout.A_CHAR
                        ? label : outputOf(action);
                row.add(new KeyboardLayout.Key(action, displayOf(action, label),
                        output, 1f, longLabel, longLabel, KeyboardLayout.ICON_NONE));
                if (row.size() >= 20) break;
            }
            if (!row.isEmpty()) rows.add(row);
            if (rows.size() >= 8) break;
        }
        if (rows.isEmpty()) return null;
        return new KeyboardLayout.Custom(id, name, true, rows);
    }

    private static KeyboardLayout.Custom parseJsonLayout(String text, String id,
                                                         String name) {
        try {
            StringBuilder clean = new StringBuilder();
            for (String line : text.split("\n")) {
                if (!line.trim().startsWith("//")) clean.append(line).append('\n');
            }
            JSONArray root = new JSONArray(clean.toString());
            List<List<KeyboardLayout.Key>> rows = new ArrayList<>();
            for (int r = 0; r < root.length() && rows.size() < 8; r++) {
                JSONArray source = root.optJSONArray(r);
                if (source == null) continue;
                List<KeyboardLayout.Key> row = new ArrayList<>();
                for (int i = 0; i < source.length() && row.size() < 20; i++) {
                    JSONObject raw = source.optJSONObject(i);
                    if (raw == null) continue;
                    JSONObject key = unwrap(raw);
                    if (key == null) continue;

                    String label = key.optString("label", "");
                    String code = key.optString("code", "");
                    int action = actionOf(code);
                    if (action == KeyboardLayout.A_CHAR && label.isEmpty()) {
                        label = code;
                    }
                    if (label.isEmpty()) {
                        label = displayOf(action, "");
                    }
                    if (label.isEmpty()) continue;

                    float width = (float) key.optDouble("width", 1);
                    if (width <= 0f) width = 1f;
                    if (width > 10f) width = 10f;

                    String longLabel = firstPopup(key);
                    String output = action == KeyboardLayout.A_CHAR
                            ? (code.isEmpty() ? label : code)
                            : outputOf(action);
                    row.add(new KeyboardLayout.Key(action,
                            displayOf(action, label), output, width,
                            longLabel, longLabel, KeyboardLayout.ICON_NONE));
                }
                if (!row.isEmpty()) rows.add(row);
            }
            if (rows.isEmpty()) return null;
            return new KeyboardLayout.Custom(id, name, true, rows);
        } catch (Exception e) {
            return null;
        }
    }

    /** Развернуть селекторы FlorisBoard до обычной клавиши. */
    private static JSONObject unwrap(JSONObject key) {
        String type = key.optString("$", "");
        if (type.equals("shift_state_selector") || type.equals("case_selector")
                || type.equals("variation_selector")
                || type.equals("keyboard_state_selector")) {
            JSONObject def = key.optJSONObject("default");
            if (def != null) return def;
            JSONObject manual = key.optJSONObject("manualOrLocked");
            if (manual != null) return manual;
            return null;
        }
        if (type.equals("multi_text_key") || type.equals("auto_text_key")
                || type.equals("text_key") || type.isEmpty()) {
            return key;
        }
        JSONObject def = key.optJSONObject("default");
        return def == null ? key : def;
    }

    private static String firstPopup(JSONObject key) {
        JSONObject popup = key.optJSONObject("popup");
        if (popup == null) return null;
        JSONObject main = popup.optJSONObject("main");
        if (main == null) main = popup;
        JSONArray labels = main.optJSONArray("labels");
        if (labels == null || labels.length() == 0) return null;
        String value = labels.optString(0, "");
        return value.isEmpty() ? null : value;
    }

    private static int actionOf(String token) {
        if (token == null) return KeyboardLayout.A_CHAR;
        String t = token.trim().toLowerCase(Locale.ROOT);
        if (t.equals("shift")) return KeyboardLayout.A_SHIFT;
        if (t.equals("space") || t.equals("пробел")) return KeyboardLayout.A_SPACE;
        if (t.equals("enter") || t.equals("return")
                || t.equals("key_enter")) return KeyboardLayout.A_ENTER;
        if (t.equals("backspace") || t.equals("delete") || t.equals("del")
                || t.equals("key_backspace")) return KeyboardLayout.A_BACKSPACE;
        if (t.equals("language") || t.equals("lang")
                || t.equals("key_language")) return KeyboardLayout.A_LANG;
        if (t.equals("symbols") || t.equals("sym")) return KeyboardLayout.A_SYMBOLS;
        if (t.equals("abc")) return KeyboardLayout.A_ABC;
        if (t.equals("emoji")) return KeyboardLayout.A_EMOJI;
        return KeyboardLayout.A_CHAR;
    }

    private static String outputOf(int action) {
        switch (action) {
            case KeyboardLayout.A_SPACE: return " ";
            default: return "";
        }
    }

    private static String displayOf(int action, String fallback) {
        switch (action) {
            case KeyboardLayout.A_SHIFT: return "\u2191";
            case KeyboardLayout.A_BACKSPACE: return "\u2190";
            case KeyboardLayout.A_ENTER: return "\u2192";
            case KeyboardLayout.A_SPACE: return "\u043F\u0440\u043E\u0431\u0435\u043B";
            case KeyboardLayout.A_LANG: return "ЯЗ";
            case KeyboardLayout.A_SYMBOLS: return "123";
            case KeyboardLayout.A_ABC: return "АБВ";
            case KeyboardLayout.A_EMOJI: return "";
            default: return fallback;
        }
    }

    // --- утилиты ----------------------------------------------------------

    private static String readText(ZipInputStream zip, int limit) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read, total = 0;
            while ((read = zip.read(buffer)) != -1) {
                total += read;
                if (total > limit) return null;
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static <T> T first(Map<String, T> map, String key) {
        return map.get(key);
    }
}
