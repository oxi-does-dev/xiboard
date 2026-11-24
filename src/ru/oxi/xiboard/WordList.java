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
 * Без Android. Ключи хранятся в свёрнутом виде: у греческого сняты
 * ударения и конечная сигма приведена к σ, поэтому «ειναι» находит «είναι».
 */
final class WordList {

    private static final String RU_ALPHABET = "абвгдежзийклмнопрстуфхцчшщъыьэюя";
    private static final String EN_ALPHABET = "abcdefghijklmnopqrstuvwxyz";
    private static final String EL_ALPHABET = "αβγδεζηθικλμνξοπρστυφχψω";

    private volatile String[] keys = new String[0];
    private volatile String[] words = new String[0];
    private volatile int[] counts = new int[0];
    private volatile Map<String, Integer> index = new HashMap<>();

    private static final class Entry {
        String display;
        int best;
        int count;

        Entry(String display, int count) {
            this.display = display;
            this.best = count;
            this.count = count;
        }

        void add(String word, int n) {
            count += n;
            if (n > best) {
                best = n;
                display = word;
            }
        }
    }

    /** Строки вида «слово\tчастота». */
    void load(List<String> lines) {
        Map<String, Entry> map = new HashMap<>();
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
            String key = WordUtil.fold(w);
            if (key.isEmpty()) continue;
            Entry old = map.get(key);
            if (old == null) map.put(key, new Entry(w, c));
            else old.add(w, c);
        }

        List<String> sorted = new ArrayList<>(map.keySet());
        Collections.sort(sorted);
        String[] k = new String[sorted.size()];
        String[] w = new String[sorted.size()];
        int[] c = new int[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            String key = sorted.get(i);
            Entry e = map.get(key);
            k[i] = key;
            w[i] = e.display;
            c[i] = e.count;
        }
        Map<String, Integer> idx = new HashMap<>(k.length * 2);
        for (int i = 0; i < k.length; i++) idx.put(k[i], i);
        keys = k;
        words = w;
        counts = c;
        index = idx;
    }

    int size() {
        return keys.length;
    }

    boolean isKnown(String word) {
        return index.containsKey(WordUtil.fold(word));
    }

    int count(String word) {
        Integer i = index.get(WordUtil.fold(word));
        return i == null ? 0 : counts[i];
    }

    /**
     * Подсказки по префиксу. Свои слова (из словаря пользователя) идут выше
     * встроенных, точное совпадение — выше всех.
     */
    List<String> suggest(String prefix, int limit, Map<String, Integer> user) {
        String p = WordUtil.fold(prefix);
        if (p.isEmpty() || limit <= 0) return Collections.emptyList();

        Map<String, Long> score = new LinkedHashMap<>();
        Map<String, String> display = new HashMap<>();

        if (user != null) {
            for (Map.Entry<String, Integer> e : user.entrySet()) {
                String word = e.getKey();
                String key = WordUtil.fold(word);
                int n = e.getValue() == null ? 0 : e.getValue();
                if (n < 2 || key.isEmpty() || !key.startsWith(p)) continue;
                long s = 5_000_000L + n * 100L;
                Long old = score.get(key);
                if (old == null || old < s) {
                    score.put(key, s);
                    display.put(key, word);
                }
            }
        }

        int i = lowerBound(p);
        while (i < keys.length && keys[i].startsWith(p)) {
            String key = keys[i];
            long s = counts[i];
            // Короткий префикс не должен вытаскивать случайное слово,
            // совпавшее с ним целиком: для «ειν» важнее «είναι».
            if (key.equals(p) && p.length() >= 4) s += 10_000_000L;
            Long old = score.get(key);
            if (old == null || old < s) {
                score.put(key, s);
                display.put(key, words[i]);
            }
            i++;
        }

        List<Map.Entry<String, Long>> all = new ArrayList<>(score.entrySet());
        Collections.sort(all, new Comparator<Map.Entry<String, Long>>() {
            @Override public int compare(Map.Entry<String, Long> a,
                                         Map.Entry<String, Long> b) {
                int c = Long.compare(b.getValue(), a.getValue());
                if (c != 0) return c;
                String wa = display.get(a.getKey());
                String wb = display.get(b.getKey());
                c = Integer.compare(wa.length(), wb.length());
                if (c != 0) return c;
                return wa.compareTo(wb);
            }
        });

        List<String> out = new ArrayList<>(limit);
        for (int n = 0; n < all.size() && out.size() < limit; n++) {
            out.add(display.get(all.get(n).getKey()));
        }
        return out;
    }

    /**
     * Автозамена: слово не из словаря и отличается от частого слова ровно
     * на одну правку. Первая буква должна совпадать — так имена и редкие
     * слова страдают меньше.
     */
    String correct(String word, Map<String, Integer> user) {
        String w = WordUtil.fold(word);
        int minLength = WordUtil.isCyrillic(w) ? 5 : 4;
        if (w.length() < minLength || w.indexOf('-') >= 0 || w.indexOf('\'') >= 0) {
            return null;
        }
        // Редкое слово из словаря может быть опечаткой: «helo» есть в
        // субтитрах, но правильнее «hello». Доверяем только частым словам.
        if (isKnown(w)) {
            int trust = WordUtil.isCyrillic(w) ? 200
                    : (WordUtil.isGreek(w) ? 80 : 1000);
            if (count(w) >= trust) return null;
        }
        if (userCount(user, w) > 0) return null;

        String alphabet;
        if (WordUtil.isCyrillic(w)) alphabet = RU_ALPHABET;
        else if (WordUtil.isAsciiWord(w)) alphabet = EN_ALPHABET;
        else if (WordUtil.isGreek(w)) alphabet = EL_ALPHABET;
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
            int u = userCount(user, c);
            if (u >= 2) s += 2_000L + u * 100L;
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
        return displayOf(best.getKey());
    }

    private String displayOf(String key) {
        Integer i = index.get(key);
        return i == null ? null : words[i];
    }

    private static int userCount(Map<String, Integer> user, String folded) {
        if (user == null) return 0;
        Integer direct = user.get(folded);
        if (direct != null) return direct;
        int best = 0;
        for (Map.Entry<String, Integer> e : user.entrySet()) {
            if (!WordUtil.fold(e.getKey()).equals(folded)) continue;
            int n = e.getValue() == null ? 0 : e.getValue();
            if (n > best) best = n;
        }
        return best;
    }

    private static void put(Map<String, Integer> map, String word, int weight) {
        Integer old = map.get(word);
        if (old == null || old < weight) map.put(word, weight);
    }

    private int lowerBound(String prefix) {
        String[] k = keys;
        int lo = 0, hi = k.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (k[mid].compareTo(prefix) < 0) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }
}
