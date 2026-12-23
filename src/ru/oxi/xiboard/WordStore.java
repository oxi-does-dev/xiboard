package ru.oxi.xiboard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Личный словарь в отдельном файле настроек, чтобы обучение не вызывало
 * слушатель настроек клавиатуры.
 */
final class WordStore {

    private static final String NAME = "xiboard_words";
    private static final String WORDS = "words";
    private static final int LIMIT = 1500;

    private WordStore() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static synchronized Map<String, Integer> all(Context c) {
        Map<String, Integer> out = new LinkedHashMap<>();
        String raw = sp(c).getString(WORDS, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String w = line.substring(0, tab).trim();
            if (w.isEmpty()) continue;
            try {
                int n = Integer.parseInt(line.substring(tab + 1).trim());
                if (n > 0) out.put(w, n);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    static synchronized int count(Context c) {
        return all(c).size();
    }

    /** @return новое число использований слова, 0 — слово не подошло. */
    static synchronized int learn(Context c, String raw) {
        String w = clean(raw);
        if (w == null) return 0;
        Map<String, Integer> map = all(c);
        Integer old = map.get(w);
        int n = (old == null ? 0 : old) + 1;
        map.put(w, n);
        save(c, map);
        return n;
    }

    /** Ручное добавление: слово сразу участвует в подсказках. */
    static synchronized boolean add(Context c, String raw) {
        String w = clean(raw);
        if (w == null) return false;
        Map<String, Integer> map = all(c);
        Integer old = map.get(w);
        map.put(w, old == null ? 2 : Math.max(2, old + 1));
        save(c, map);
        return true;
    }

    static synchronized void remove(Context c, String raw) {
        String w = clean(raw);
        if (w == null) return;
        Map<String, Integer> map = all(c);
        if (map.remove(w) != null) save(c, map);
    }

    /** Заменить личный словарь (импорт настроек). */
    static synchronized void replaceAll(Context c, Map<String, Integer> words) {
        Map<String, Integer> map = new LinkedHashMap<>();
        if (words != null) {
            for (Map.Entry<String, Integer> e : words.entrySet()) {
                String w = clean(e.getKey());
                if (w == null) continue;
                int n = e.getValue() == null ? 0 : e.getValue();
                if (n > 0) map.put(w, n);
            }
        }
        save(c, map);
    }

    static synchronized void clear(Context c) {
        sp(c).edit().remove(WORDS).apply();
    }

    private static String clean(String raw) {
        if (raw == null) return null;
        String w = WordUtil.normalize(raw.trim());
        if (w.length() < 2 || w.length() > 32) return null;
        if (!WordUtil.hasLetter(w)) return null;
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i);
            if (!Character.isLetter(ch) && ch != '\'' && ch != '-') return null;
        }
        return w;
    }

    private static void save(Context c, Map<String, Integer> map) {
        if (map.size() > LIMIT) {
            List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
            Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
                @Override public int compare(Map.Entry<String, Integer> a,
                                             Map.Entry<String, Integer> b) {
                    return Integer.compare(b.getValue(), a.getValue());
                }
            });
            Map<String, Integer> cut = new LinkedHashMap<>();
            for (int i = 0; i < LIMIT; i++) {
                Map.Entry<String, Integer> e = list.get(i);
                cut.put(e.getKey(), e.getValue());
            }
            map = cut;
        }
        StringBuilder b = new StringBuilder(map.size() * 12);
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            b.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        sp(c).edit().putString(WORDS, b.toString()).apply();
    }
}
