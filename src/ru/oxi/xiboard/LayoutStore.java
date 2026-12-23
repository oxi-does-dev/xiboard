package ru.oxi.xiboard;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Пользовательские раскладки: JSON-файлы в filesDir/layouts. */
final class LayoutStore {

    private static final String DIR = "layouts";

    private final Context ctx;

    LayoutStore(Context context) {
        this.ctx = context.getApplicationContext();
    }

    private File dir() {
        File d = new File(ctx.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Загрузить все файлы и заменить статический список раскладок. */
    void load() {
        KeyboardLayout.clearCustoms();
        File[] files = dir().listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.isFile() || !f.getName().endsWith(".json")) continue;
            try {
                KeyboardLayout.Custom c = parse(new JSONObject(read(f)));
                if (c != null) KeyboardLayout.putCustom(c);
            } catch (Exception ignored) {
            }
        }
    }

    /** Сохранить раскладку; при новом id возвращается объект с id. */
    KeyboardLayout.Custom save(KeyboardLayout.Custom source) {
        if (source == null || source.rows == null || source.rows.isEmpty()) {
            return null;
        }
        String id = cleanId(source.id);
        if (id.isEmpty()) id = "custom_" + System.currentTimeMillis();
        KeyboardLayout.Custom out = new KeyboardLayout.Custom(
                id, cleanName(source.name), source.shift, source.rows,
                source.pages, source.autoFill, source.dict);
        try {
            write(new File(dir(), id + ".json"), toJson(out).toString(2));
            KeyboardLayout.putCustom(out);
            Prefs.of(ctx).edit()
                    .putLong(Prefs.LAYOUTS_REV, System.currentTimeMillis())
                    .apply();
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    void delete(String id) {
        String raw = cleanId(id);
        if (raw.isEmpty()) return;
        File f = new File(dir(), raw + ".json");
        if (f.exists()) f.delete();
        KeyboardLayout.removeCustom(raw);
        Prefs.of(ctx).edit()
                .putLong(Prefs.LAYOUTS_REV, System.currentTimeMillis())
                .apply();
    }

    String export(KeyboardLayout.Custom c) {
        try {
            return toJson(c).toString(2);
        } catch (Exception e) {
            return null;
        }
    }

    KeyboardLayout.Custom importJson(String text) {
        try {
            JSONObject o = new JSONObject(text);
            if (cleanId(o.optString("id", "")).isEmpty()) {
                o.put("id", "custom_" + System.currentTimeMillis());
            }
            KeyboardLayout.Custom c = parse(o);
            if (c == null) return null;
            return save(c);
        } catch (Exception e) {
            return null;
        }
    }

    private JSONObject toJson(KeyboardLayout.Custom c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", c.id);
        o.put("name", c.name);
        o.put("shift", c.shift);
        o.put("fill", c.autoFill);
        if (c.dict != null) o.put("dict", c.dict);
        o.put("rows", rowsToJson(c.rows));
        if (!c.pages.isEmpty()) {
            JSONObject pages = new JSONObject();
            for (java.util.Map.Entry<Integer, List<List<KeyboardLayout.Key>>> e
                    : c.pages.entrySet()) {
                pages.put(String.valueOf(e.getKey()), rowsToJson(e.getValue()));
            }
            o.put("pages", pages);
        }
        return o;
    }

    private JSONArray rowsToJson(List<List<KeyboardLayout.Key>> rows)
            throws Exception {
        JSONArray out = new JSONArray();
        for (List<KeyboardLayout.Key> row : rows) {
            JSONArray keys = new JSONArray();
            for (KeyboardLayout.Key k : row) {
                JSONObject key = new JSONObject();
                key.put("a", k.action);
                key.put("l", k.label);
                key.put("o", k.output);
                key.put("w", k.weight);
                if (k.longLabel != null) key.put("ll", k.longLabel);
                if (k.longOutput != null) key.put("lo", k.longOutput);
                if (k.alts != null && k.alts.length > 0) {
                    JSONArray labels = new JSONArray();
                    JSONArray outputs = new JSONArray();
                    for (int i = 0; i < k.alts.length; i++) {
                        labels.put(k.altLabels != null && i < k.altLabels.length
                                && k.altLabels[i] != null ? k.altLabels[i] : "");
                        outputs.put(k.alts[i] == null ? "" : k.alts[i]);
                    }
                    key.put("al", labels);
                    key.put("ao", outputs);
                }
                if (k.icon != KeyboardLayout.ICON_NONE) key.put("i", k.icon);
                if (k.fixed > 0) key.put("f", k.fixed);
                if (k.fillColor != 0) key.put("fc", k.fillColor);
                if (k.textColor != 0) key.put("tc", k.textColor);
                if (k.textSize != 0) key.put("ts", k.textSize);
                keys.put(key);
            }
            out.put(keys);
        }
        return out;
    }

    private KeyboardLayout.Custom parse(JSONObject o) {
        String id = cleanId(o.optString("id", ""));
        if (id.isEmpty()) return null;
        String name = cleanName(o.optString("name", "Раскладка"));
        boolean shift = o.optBoolean("shift", true);
        boolean autoFill = o.optBoolean("fill", true);
        JSONArray rows = o.optJSONArray("rows");
        if (rows == null || rows.length() == 0) return null;

        List<List<KeyboardLayout.Key>> out = parseRows(rows);
        if (out.isEmpty()) return null;

        java.util.Map<Integer, List<List<KeyboardLayout.Key>>> pages =
                new java.util.LinkedHashMap<>();
        JSONObject pageObj = o.optJSONObject("pages");
        if (pageObj != null) {
            java.util.Iterator<String> keys = pageObj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                int page;
                try {
                    page = Integer.parseInt(key);
                } catch (Exception e) {
                    continue;
                }
                if (page == KeyboardLayout.PAGE_LETTERS) continue;
                JSONArray pageRows = pageObj.optJSONArray(key);
                if (pageRows == null) continue;
                List<List<KeyboardLayout.Key>> parsed = parseRows(pageRows);
                if (!parsed.isEmpty()) pages.put(page, parsed);
            }
        }
        return new KeyboardLayout.Custom(id, name, shift, out, pages, autoFill);
    }

    private List<List<KeyboardLayout.Key>> parseRows(JSONArray rows) {
        List<List<KeyboardLayout.Key>> out = new ArrayList<>();
        for (int r = 0; r < rows.length(); r++) {
            JSONArray keys = rows.optJSONArray(r);
            if (keys == null) continue;
            List<KeyboardLayout.Key> row = new ArrayList<>();
            for (int i = 0; i < keys.length(); i++) {
                JSONObject key = keys.optJSONObject(i);
                if (key == null) continue;
                row.add(parseKey(key));
            }
            if (!row.isEmpty()) out.add(row);
        }
        return out;
    }

    private KeyboardLayout.Key parseKey(JSONObject o) {
        int action = o.optInt("a", KeyboardLayout.A_CHAR);
        if (action < KeyboardLayout.A_CHAR || action > KeyboardLayout.A_SYMBOLS1) {
            action = KeyboardLayout.A_CHAR;
        }
        String label = o.optString("l", "");
        String output = o.optString("o", "");
        if (label.isEmpty()) label = defaultLabel(action);
        if (output.isEmpty()) {
            output = action == KeyboardLayout.A_SPACE ? " " : label;
        }
        float weight = (float) o.optDouble("w", 1);
        if (weight <= 0) weight = 1;
        String longLabel = o.has("ll") ? o.optString("ll", null) : null;
        String longOutput = o.has("lo") ? o.optString("lo", null) : null;
        int icon = o.optInt("i", action == KeyboardLayout.A_EMOJI
                ? KeyboardLayout.ICON_EMOJI : KeyboardLayout.ICON_NONE);
        float fixed = (float) o.optDouble("f", 0);
        if (fixed < 0) fixed = 0;
        if (fixed > 200) fixed = 200;
        int fillColor = o.optInt("fc", 0);
        int textColor = o.optInt("tc", 0);
        int textSize = o.optInt("ts", 0);
        if (textSize < 0) textSize = 0;
        if (textSize > 200) textSize = 200;
        String[] altLabels = null;
        String[] altOutputs = null;
        JSONArray altArray = o.optJSONArray("ao");
        if (altArray != null && altArray.length() > 0) {
            altOutputs = new String[altArray.length()];
            for (int i = 0; i < altArray.length(); i++) {
                altOutputs[i] = altArray.optString(i, "");
            }
            JSONArray labelArray = o.optJSONArray("al");
            if (labelArray != null && labelArray.length() == altArray.length()) {
                altLabels = new String[labelArray.length()];
                for (int i = 0; i < labelArray.length(); i++) {
                    altLabels[i] = labelArray.optString(i, "");
                }
            } else {
                altLabels = altOutputs.clone();
            }
        }
        if (altOutputs != null) {
            return new KeyboardLayout.Key(action, label, output, weight,
                    longLabel, longOutput, icon, fixed,
                    fillColor, textColor, textSize, altLabels, altOutputs);
        }
        return new KeyboardLayout.Key(action, label, output, weight,
                longLabel, longOutput, icon, fixed,
                fillColor, textColor, textSize);
    }

    private static String defaultLabel(int action) {
        switch (action) {
            case KeyboardLayout.A_SPACE: return "пробел";
            case KeyboardLayout.A_ENTER: return "\u2192";
            case KeyboardLayout.A_BACKSPACE: return "\u2190";
            case KeyboardLayout.A_SHIFT: return "\u2191";
            case KeyboardLayout.A_LANG: return "ЯЗ";
            case KeyboardLayout.A_SYMBOLS: return "123";
            case KeyboardLayout.A_ABC: return "АБВ";
            case KeyboardLayout.A_EMOJI: return "";
            case KeyboardLayout.A_SYMBOLS2: return "#+=";
            case KeyboardLayout.A_SYMBOLS1: return "123";
            default: return "";
        }
    }

    private static String cleanId(String id) {
        if (id == null) return "";
        String s = id.trim();
        if (s.startsWith("custom:")) s = s.substring("custom:".length());
        return s.replaceAll("[^a-zA-Z0-9_]", "");
    }

    private static String cleanName(String name) {
        if (name == null) return "Раскладка";
        String s = name.trim();
        return s.isEmpty() ? "Раскладка" : s;
    }

    private static String read(File f) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8));
        try {
            StringBuilder b = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            return b.toString();
        } finally {
            r.close();
        }
    }

    private static void write(File f, String text) throws Exception {
        OutputStreamWriter w = new OutputStreamWriter(
                new FileOutputStream(f), StandardCharsets.UTF_8);
        try {
            w.write(text);
        } finally {
            w.close();
        }
    }
}
