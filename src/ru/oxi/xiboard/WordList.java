package ru.oxi.xiboard;

import java.util.ArrayList;
import java.util.Arrays;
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

    /** Полный список словоформ: защищает настоящие слова от автозамены. */
    interface KnownWords {
        boolean contains(String word);
    }

    private static final String RU_ALPHABET = "абвгдежзийклмнопрстуфхцчшщъыьэюя";
    private static final String EN_ALPHABET = "abcdefghijklmnopqrstuvwxyz";
    private static final String EL_ALPHABET = "αβγδεζηθικλμνξοπρστυφχψω";

    private volatile String[] keys = new String[0];
    private volatile String[] words = new String[0];
    private volatile int[] counts = new int[0];
    private volatile KnownWords knownWords;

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
        keys = k;
        words = w;
        counts = c;
    }

    /** Полные словоформы (фильтр Блума); можно не задавать. */
    void setKnownWords(KnownWords known) {
        knownWords = known;
    }

    /** Настоящая словоформа, даже если её нет в частотном списке. */
    boolean completeKnown(String word) {
        KnownWords k = knownWords;
        if (k == null) return false;
        String folded = WordUtil.fold(word);
        return !folded.isEmpty() && k.contains(folded);
    }

    int size() {
        return keys.length;
    }

    boolean isKnown(String word) {
        return find(WordUtil.fold(word)) >= 0;
    }

    int count(String word) {
        int i = find(WordUtil.fold(word));
        return i < 0 ? 0 : counts[i];
    }

    /** Двоичный поиск по отсортированным ключам: без лишней карты в памяти. */
    private int find(String key) {
        String[] k = keys;
        if (key == null || key.isEmpty() || k.length == 0) return -1;
        return Arrays.binarySearch(k, key);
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
            // совпавшее с ним целиком: для «прив» важнее «привет»,
            // для «ειν» — «είναι». Точное слово получает приоритет
            // только когда набрано почти целиком.
            if (key.equals(p) && p.length() >= 6) s += 10_000_000L;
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
     * Свайп-ввод: подбирает слово по последовательности клавиш под пальцем.
     * Лишние клавиши на пути и пропущенные буквы допускаются.
     */
    List<String> swipe(String path, int limit, Map<String, Integer> user) {
        return swipe(path, limit, user, null, null, null, 0f);
    }

    /**
     * Свайп с геометрией: кроме букв пути учитывается, где именно
     * проходил палец. Без координт работает по-старому.
     */
    List<String> swipe(String path, int limit, Map<String, Integer> user,
                       float[] xs, float[] ys,
                       Map<Character, float[]> centers, float keySize) {
        String p = WordUtil.fold(path);
        if (p.length() < 2 || limit <= 0) return Collections.emptyList();

        Map<String, Long> score = new LinkedHashMap<>();
        Map<String, String> display = new HashMap<>();
        // С геометрией первую букву можно не требовать: палец мог лечь
        // на соседнюю клавишу, а «мой» остаётся «мой», а не «ной».
        boolean geo = xs != null && ys != null && centers != null
                && keySize > 0f && p.length() > 1;

        if (user != null) {
            for (Map.Entry<String, Integer> e : user.entrySet()) {
                String word = e.getKey();
                String key = WordUtil.fold(word);
                int n = e.getValue() == null ? 0 : e.getValue();
                if (n < 1 || key.isEmpty()) continue;
                long s = swipeScore(p, key, geo);
                if (s <= 0) continue;
                // Своё слово важнее встроенного при похожем совпадении,
                // но не должно перебивать точный путь случайным префиксом.
                s += 500_000L + Math.min(n, 1000) * 500L;
                Long old = score.get(key);
                if (old == null || old < s) {
                    score.put(key, s);
                    display.put(key, word);
                }
            }
        }

        String[] k = keys;
        String[] w = words;
        int[] c = counts;
        for (int i = 0; i < k.length; i++) {
            String key = k[i];
            long s = swipeScore(p, key, geo);
            if (s <= 0) continue;
            s += Math.min(c[i], 200_000);
            Long old = score.get(key);
            if (old == null || old < s) {
                score.put(key, s);
                display.put(key, w[i]);
            }
        }

        List<Map.Entry<String, Long>> all = new ArrayList<>(score.entrySet());
        Collections.sort(all, new Comparator<Map.Entry<String, Long>>() {
            @Override public int compare(Map.Entry<String, Long> a,
                                         Map.Entry<String, Long> b) {
                int x = Long.compare(b.getValue(), a.getValue());
                if (x != 0) return x;
                String wa = display.get(a.getKey());
                String wb = display.get(b.getKey());
                x = Integer.compare(wa.length(), wb.length());
                if (x != 0) return x;
                return wa.compareTo(wb);
            }
        });

        if (xs != null && ys != null && centers != null && keySize > 0f
                && all.size() > 1) {
            // Геометрия решает, частота только добирает. Считаем форму
            // для верхушки списка: остальные всё равно не победят.
            int top = Math.min(all.size(), 500);
            Map<String, Integer> mine = new HashMap<>();
            if (user != null) {
                for (Map.Entry<String, Integer> u : user.entrySet()) {
                    int n = u.getValue() == null ? 0 : u.getValue();
                    if (n > 0) mine.put(WordUtil.fold(u.getKey()), n);
                }
            }
            final Map<String, Long> shaped = new HashMap<>();
            for (int i = 0; i < top; i++) {
                Map.Entry<String, Long> e = all.get(i);
                String word = display.get(e.getKey());
                float d = SwipeShape.distance(word, xs, ys, centers, keySize);
                if (d > 2.4f) continue;
                // Форма умножается на логарифм частоты. Так редкое слово
                // с точной траекторией обгоняет частое, но близкие по
                // форме слова («дела» и «дейла») решает частота.
                double den = 0.10 + d;
                double quality = 1.0 / (den * den);
                // Степенная частота: она должна перевешивать почти
                // одинаковые траектории («дела»/«детка», «сладкий»/
                // «складки»), но не точную редкую форму.
                double weight = 2.0 + Math.pow(1.0 + Math.max(0, count(word)), 0.25);
                Integer u = mine.get(e.getKey());
                if (u != null) weight += 2.0 + Math.pow(1.0 + u, 0.25);
                shaped.put(e.getKey(),
                        (long) (quality * weight * 10_000_000.0));
            }
            if (!shaped.isEmpty()) {
                all = new ArrayList<>(shaped.size());
                for (String kk : shaped.keySet()) {
                    all.add(new java.util.AbstractMap.SimpleEntry<>(
                            kk, shaped.get(kk)));
                }
                Collections.sort(all, new Comparator<Map.Entry<String, Long>>() {
                    @Override public int compare(Map.Entry<String, Long> a,
                                                 Map.Entry<String, Long> b) {
                        int x = Long.compare(b.getValue(), a.getValue());
                        if (x != 0) return x;
                        return a.getKey().compareTo(b.getKey());
                    }
                });
            }
        }

        List<String> out = new ArrayList<>(limit);
        for (int i = 0; i < all.size() && out.size() < limit; i++) {
            out.add(display.get(all.get(i).getKey()));
        }
        return out;
    }

    /**
     * Насколько слово похоже на путь свайпа. Путь содержит много лишних
     * клавиш: палец проходит через соседние буквы, поэтому сравниваем
     * слово с путём как подпоследовательность. Частота слова добавляется
     * вызывающим кодом и решает спор равных кандидатов.
     */
    private static long swipeScore(String path, String word) {
        return swipeScore(path, word, false);
    }

    private static long swipeScore(String path, String word, boolean allowOtherFirst) {
        int pl = path.length(), wl = word.length();
        if (pl < 2 || wl < 2) return 0;
        boolean firstMatches = word.charAt(0) == path.charAt(0);
        if (!firstMatches && !allowOtherFirst) return 0;
        // Слово заметно длиннее пути — обычно это случайная
        // подпоследовательность, а не то, что человек провёл пальцем.
        if (wl > pl + 3) return 0;

        int lcs = lcs(path, word);
        int missed = wl - lcs;
        int allowedMiss = wl <= 4 ? 1 : (wl <= 7 ? 2 : 3);
        if (missed > allowedMiss) return 0;

        int extraPath = pl - lcs;
        if (extraPath > 28 + wl * 2) return 0;

        long score = (long) lcs * 1_000_000L / wl;
        score += (long) lcs * 220_000L / pl;
        score += Math.min(wl, 10) * 15_000L;
        if (word.charAt(wl - 1) == path.charAt(pl - 1)) score += 250_000L;
        // Чужая первая буква допустима только ради геометрии: буквенный
        // путь её не подтверждает, поэтому кандидат идёт ниже равных.
        if (!firstMatches) score -= 220_000L;
        score -= (long) missed * 170_000L;
        score -= (long) extraPath * 2_000L;

        // Слишком короткое слово на длинном пути — обычно случайная
        // подпоследовательность, а не то, что хотел написать человек.
        double ratio = pl / (double) wl;
        if (ratio > 3.0) score -= (long) ((ratio - 3.0) * 70_000L);
        return Math.max(0L, score);
    }

    private static int lcs(String a, String b) {
        int[] dp = new int[b.length() + 1];
        for (int i = 1; i <= a.length(); i++) {
            int prev = 0;
            char c = a.charAt(i - 1);
            for (int j = 1; j <= b.length(); j++) {
                int old = dp[j];
                if (c == b.charAt(j - 1)) dp[j] = prev + 1;
                else if (dp[j - 1] > dp[j]) dp[j] = dp[j - 1];
                prev = old;
            }
        }
        return dp[b.length()];
    }

    /**
     * Похоже на грамматическую форму уже известного слова. Английские
     * -ed/-ing/-s/-er и русские падежные/глагольные окончания. Опечатки
     * вроде «малоко» или «helo» под это не подходят и всё ещё исправляются.
     */
    private boolean plausibleForm(String w) {
        if (WordUtil.isAsciiWord(w)) {
            String[] suffixes = {"ing", "est", "ed", "er", "es", "ly", "s", "d"};
            for (String suffix : suffixes) {
                if (!w.endsWith(suffix)) continue;
                String stem = w.substring(0, w.length() - suffix.length());
                if (stem.length() >= 3 && stemKnown(stem)) return true;
            }
            return false;
        }
        if (WordUtil.isCyrillic(w)) {
            String[] suffixes = {
                    "ыми", "ими", "ого", "его", "ому", "ему",
                    "ая", "яя", "ое", "ее", "ые", "ие",
                    "ой", "ей", "ом", "ем", "ах", "ях", "ам", "ям",
                    "ов", "ев", "ий", "ый", "ых", "их", "ым", "им",
                    "ую", "юю", "еть", "ать", "ить", "ыть",
                    "ешь", "ишь", "ете", "ите", "ет", "ит", "ют", "ят",
                    "ат", "ут", "ла", "ло", "ли", "ал", "ял", "ил", "ыл",
                    "ть", "ти", "ся", "сь",
                    "а", "я", "ы", "и", "е", "у", "ю", "о"
            };
            for (String suffix : suffixes) {
                if (!w.endsWith(suffix)) continue;
                String stem = w.substring(0, w.length() - suffix.length());
                if (stem.length() >= 4 && isKnown(stem)) return true;
            }
        }
        return false;
    }

    /** Основа с учётом английских правил: stopped → stop, making → make, studied → study. */
    private boolean stemKnown(String stem) {
        if (isKnown(stem)) return true;
        int n = stem.length();
        if (n > 3 && stem.charAt(n - 1) == stem.charAt(n - 2)
                && isKnown(stem.substring(0, n - 1))) {
            return true;
        }
        if (stem.endsWith("i") && isKnown(stem.substring(0, n - 1) + "y")) {
            return true;
        }
        return isKnown(stem + "e");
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
        // Настоящая словоформа из полного списка — не трогаем, даже если
        // её нет в частотном словаре. Это главная защита от «исправил
        // нормальное слово на другое»: редкие падежи, фамилии, глаголы.
        if (completeKnown(w)) return null;
        // Слово из частотного словаря тоже считаем нормальным, если оно
        // не совсем редкое. Совсем редкие записи часто оказываются
        // опечатками субтитров («helo», 580) — их можно исправить.
        if (isKnown(w)) {
            int trust = WordUtil.isCyrillic(w) ? 20
                    : (WordUtil.isGreek(w) ? 80 : 1000);
            if (count(w) >= trust) return null;
        }
        if (userCount(user, w) > 0) return null;

        // «farmed» — это форма известного «farm», а не опечатка «farmer».
        // Такие слова не трогаем: лучше не исправить опечатку, чем
        // переписать нормальное слово.
        if (plausibleForm(w)) return null;

        String alphabet;
        if (WordUtil.isCyrillic(w)) alphabet = RU_ALPHABET;
        else if (WordUtil.isAsciiWord(w)) alphabet = EN_ALPHABET;
        else if (WordUtil.isGreek(w)) alphabet = EL_ALPHABET;
        else return null;

        // Заменять слово имеет смысл только на достаточно частое:
        // опечатку исправляют на распространённое слово, а не на редкое.
        int minFrequency = WordUtil.isGreek(w) ? 400 : 1500;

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
        int base = count(w);
        List<Map.Entry<String, Long>> found = new ArrayList<>();
        for (Map.Entry<String, Integer> e : candidates.entrySet()) {
            String c = e.getKey();
            if (c.length() < 3) continue;
            int fc = count(c);
            if (fc < minFrequency) continue;
            boolean firstChanged = c.charAt(0) != first;
            if (firstChanged) {
                // Первую букву меняем только у слова, которого нет в
                // словаре вовсе, и только когда отличается ровно она:
                // «жобрый» -> «добрый», но «лампа» не трогаем.
                if (base > 0) continue;
                // Короткие русские имена («Жанна», «Инна») слишком похожи
                // на опечатки: первую букву меняем только с шести букв,
                // где «жобрый» уже точно не имя.
                if (WordUtil.isCyrillic(w) && w.length() < 6) continue;
                if (!c.substring(1).equals(w.substring(1))) continue;
                if (fc < minFrequency * 2) continue;
            }
            long s = (long) fc * e.getValue() / 100L;
            int u = userCount(user, c);
            if (u >= 2) s += 2_000L + u * 100L;
            if (firstChanged) s = s * 80L / 100L;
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
        if (best.getValue() < 60) return null;
        if (best.getValue() < 3L * (base + 1L)) return null;
        // И само слово должно быть заметно реже исправления (в 20 раз).
        // Иначе это не опечатка, а два нормальных слова рядом по частоте.
        if (base > 0 && count(best.getKey()) < 20L * base) return null;
        return displayOf(best.getKey());
    }

    private String displayOf(String key) {
        int i = find(key);
        return i < 0 ? null : words[i];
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
