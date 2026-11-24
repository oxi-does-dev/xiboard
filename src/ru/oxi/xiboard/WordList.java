package ru.oxi.xiboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Встроенный словарь: алфавитный порядок, частота, подсказки, автозамена.
 * Без Android.
 */
final class WordList {

    private static final String RU_ALPHABET = "абвгдежзийклмнопрстуфхцчшщъыьэюя";
    private static final String EN_ALPHABET = "abcdefghijklmnopqrstuvwxyz";

    private volatile String[] words = new String[0];
    private volatile int[] counts = new int[0];
    private volatile Map<String, Integer> index = new HashMap<>();

    /** Строки вида «слово\tчастота». */
    void load(List<String> lines) {
        Map<String, Integer> map = new HashMap<>();
        for (String line : lines) {
            if (line == null || line.isEmpty()) continue;
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            String w = line.substring(0, tab).trim();
            if (w.isEmpty()) continue;
            int c;
            try {
                c = Integer.parseInt(line.substring(tab + 1).trim());
            } catch (NumberFormatException e) {
                continue;
            }
            Integer old = map.get(w);
            map.put(w, old == null ? c : old + c);
        }

        List<String> sorted = new ArrayList<>(map.keySet());
        Collections.sort(sorted);
        String[] w = new String[sorted.size()];
        int[] c = new int[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            w[i] = sorted.get(i);
            c[i] = map.get(w[i]);
        }
        Map<String, Integer> idx = new HashMap<>(w.length * 2);
        for (int i = 0; i < w.length; i++) idx.put(w[i], i);
        index = idx;
        words = w;
        counts = c;
    }

    int size() {
        return words.length;
    }

    boolean isKnown(String word) {
        return index.containsKey(WordUtil.normalize(word));
    }

    int count(String word) {
        Integer i = index.get(WordUtil.normalize(word));
        return i == null ? 0 : counts[i];
    }

    /**
     * Подсказки по префиксу. Свои слова (из словаря пользователя) идут выше
     * встроенных, точное совпадение — выше всех.
     */
    List<String> suggest(String prefix, int limit, Map<String, Integer> user) {
        String p = WordUtil.normalize(prefix);
        if (p.isEmpty() || limit <= 0) return Collections.emptyList();

        Map<String, Long> score = new LinkedHashMap<>();

        if (user != null) {
            for (Map.Entry<String, Integer> e : user.entrySet()) {
                String w = e.getKey();
                int n = e.getValue() == null ? 0 : e.getValue();
                if (n < 2 || !w.startsWith(p)) continue;
                score.put(w, 5_000_000L + n * 100L);
            }
        }

        int i = lowerBound(p);
        while (i < words.length && words[i].startsWith(p)) {
            String w = words[i];
            long s = counts[i];
            if (w.equals(p)) s += 10_000_000L;
            Long old = score.get(w);
            if (old == null || old < s) score.put(w, s);
            i++;
        }

        List<Map.Entry<String, Long>> all = new ArrayList<>(score.entrySet());
        Collections.sort(all, new Comparator<Map.Entry<String, Long>>() {
            @Override public int compare(Map.Entry<String, Long> a,
                                         Map.Entry<String, Long> b) {
                int c = Long.compare(b.getValue(), a.getValue());
                if (c != 0) return c;
                c = Integer.compare(a.getKey().length(), b.getKey().length());
                if (c != 0) return c;
                return a.getKey().compareTo(b.getKey());
            }
        });

        List<String> out = new ArrayList<>(limit);
        for (int k = 0; k < all.size() && out.size() < limit; k++) {
            out.add(all.get(k).getKey());
        }
        return out;
    }

    /**
     * Автозамена: слово не из словаря и отличается от частого слова ровно
     * на одну правку. Первая буква должна совпадать — так имена и редкие
     * слова страдают меньше.
     */
    String correct(String word, Map<String, Integer> user) {
        String w = WordUtil.normalize(word);
        int minLength = WordUtil.isCyrillic(w) ? 5 : 4;
        if (w.length() < minLength || w.indexOf('-') >= 0 || w.indexOf('\'') >= 0) {
            return null;
        }
        if (isKnown(w)) return null;
        if (user != null && user.containsKey(w)) return null;

        String alphabet;
        if (WordUtil.isCyrillic(w)) alphabet = RU_ALPHABET;
        else if (WordUtil.isAsciiWord(w)) alphabet = EN_ALPHABET;
        else return null;

        // Правка + вес: пропущенная буква и перестановка встречаются чаще,
        // чем замена. Без веса «helo» превращалось в help, а не в hello.
        Map<String, Integer> candidates = new HashMap<>();
        int n = w.length();

        for (int i = 0; i < n; i++) {                     // удалить букву
            put(candidates, w.substring(0, i) + w.substring(i + 1), 120);
        }
        for (int i = 0; i + 1 < n; i++) {                 // переставить
            put(candidates, w.substring(0, i) + w.charAt(i + 1)
                    + w.charAt(i) + w.substring(i + 2), 160);
        }
        for (int i = 0; i < n; i++) {                     // заменить
            for (int k = 0; k < alphabet.length(); k++) {
                char c = alphabet.charAt(k);
                if (c == w.charAt(i)) continue;
                put(candidates, w.substring(0, i) + c + w.substring(i + 1), 100);
            }
        }
        for (int i = 0; i <= n; i++) {                    // вставить
            for (int k = 0; k < alphabet.length(); k++) {
                put(candidates, w.substring(0, i) + alphabet.charAt(k) + w.substring(i), 180);
            }
        }

        char first = w.charAt(0);
        List<Map.Entry<String, Long>> found = new ArrayList<>();
        for (Map.Entry<String, Integer> e : candidates.entrySet()) {
            String c = e.getKey();
            if (c.length() < 3 || c.charAt(0) != first) continue;
            int fc = count(c);
            if (fc <= 0) continue;
            long s = (long) fc * e.getValue() / 100L;
            if (user != null) {
                Integer u = user.get(c);
                if (u != null && u >= 2) s += 2_000L + u * 100L;
            }
            found.add(new java.util.AbstractMap.SimpleEntry<>(c, s));
        }
        if (found.isEmpty()) return null;

        Collections.sort(found, new Comparator<Map.Entry<String, Long>>() {
            @Override public int compare(Map.Entry<String, Long> a,
                                         Map.Entry<String, Long> b) {
                int x = Long.compare(b.getValue(), a.getValue());
                if (x != 0) return x;
                return a.getKey().compareTo(b.getKey());
            }
        });

        Map.Entry<String, Long> best = found.get(0);
        long base = count(w);
        if (best.getValue() < 60) return null;
        if (best.getValue() < 3L * (base + 1L)) return null;
        return best.getKey();
    }

    private static void put(Map<String, Integer> map, String word, int weight) {
        Integer old = map.get(word);
        if (old == null || old < weight) map.put(word, weight);
    }

    private int lowerBound(String prefix) {
        String[] w = words;
        int lo = 0, hi = w.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (w[mid].compareTo(prefix) < 0) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }
}
