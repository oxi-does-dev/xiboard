package ru.oxi.xiboard;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Следующее слово: пары «предыдущее → следующее», которые клавиатура
 * запоминает сама, плюс небольшой набор частых пар, чтобы подсказки
 * работали с первого дня. Хранится в files/next.txt строками
 * {@code предыдущее<TAB>следующее<TAB>сколько раз}. Без Android:
 * путь к папке передаётся снаружи, поэтому логика проверяется тестами.
 */
final class NextWords {

    private static final String FILE = "next.txt";
    private static final String FILE3 = "next3.txt";
    private static final int LIMIT = 6000;
    private static final int MAX_WORD = 32;
    private static final char SEP = '\u0001';

    /** Частые пары, с которых начинается обучение. */
    private static final String[][] SEED = {
            {"добрый", "день"}, {"доброе", "утро"}, {"добрый", "вечер"},
            {"спокойной", "ночи"}, {"как", "дела"}, {"что", "делаешь"},
            {"что", "такое"}, {"где", "ты"}, {"кто", "это"},
            {"я", "думаю"}, {"я", "знаю"}, {"я", "хочу"}, {"я", "не"},
            {"мне", "кажется"}, {"мне", "нужно"}, {"мне", "нравится"},
            {"ты", "можешь"}, {"ты", "знаешь"}, {"ты", "хочешь"},
            {"мы", "можем"}, {"мы", "будем"}, {"мы", "уже"},
            {"это", "не"}, {"это", "очень"}, {"это", "просто"},
            {"в", "том"}, {"в", "этом"}, {"в", "течение"}, {"в", "общем"},
            {"на", "самом"}, {"на", "этот"}, {"на", "следующей"},
            {"с", "добрым"}, {"с", "удовольствием"}, {"с", "тобой"},
            {"не", "знаю"}, {"не", "могу"}, {"не", "надо"}, {"не", "стоит"},
            {"не", "забудь"}, {"не", "переживай"},
            {"до", "свидания"}, {"до", "встречи"}, {"до", "завтра"},
            {"всё", "хорошо"}, {"всё", "будет"}, {"всё", "равно"},
            {"так", "что"}, {"так", "и"}, {"так", "себе"},
            {"пожалуйста", "помоги"}, {"большое", "спасибо"},
            {"спасибо", "большое"}, {"извини", "пожалуйста"},
            {"давай", "сделаем"}, {"давай", "поговорим"},
            {"нет", "проблем"}, {"нет", "времени"},
            {"есть", "вопрос"}, {"есть", "идея"}, {"есть", "ли"},
            {"может", "быть"}, {"надо", "сделать"}, {"нужно", "сделать"},
            {"хорошо", "что"}, {"хорошо", "бы"}, {"ладно", "давай"},
            {"когда", "ты"}, {"когда", "будет"}, {"почему", "ты"},
            {"сколько", "времени"}, {"где", "находится"},
            {"сегодня", "утром"}, {"завтра", "утром"},
            {"в", "порядке"}, {"как", "обычно"}, {"как", "раз"},
            {"то", "есть"}, {"при", "этом"}, {"для", "того"},
            {"мой", "друг"}, {"моя", "жена"}, {"мои", "друзья"},
            {"new", "york"}, {"thank", "you"}, {"good", "morning"},
            {"good", "evening"}, {"good", "night"}, {"how", "are"},
            {"i", "am"}, {"i", "think"}, {"i", "want"}, {"i", "know"},
            {"i", "don't"}, {"i", "have"}, {"i", "will"}, {"i", "can"},
            {"you", "are"}, {"you", "can"}, {"you", "know"},
            {"we", "are"}, {"we", "can"}, {"we", "will"},
            {"it", "is"}, {"it", "was"}, {"is", "not"}, {"that", "is"},
            {"this", "is"}, {"see", "you"}, {"thank", "you"},
            {"of", "course"}, {"no", "problem"}, {"let", "me"},
            {"let", "us"}, {"looking", "forward"}, {"by", "the"},
            {"on", "the"}, {"in", "the"}, {"at", "the"}, {"to", "the"},
            {"as", "soon"}, {"as", "well"}, {"see", "you"}
    };

    private final File file;
    private final File file3;
    private final Map<String, Integer> pairs = new HashMap<>();
    /** Тройки «два предыдущих слова → следующее» для контекста. */
    private final Map<String, Integer> triples = new HashMap<>();
    private boolean dirty;
    private int dirtyCount;

    NextWords(File dir) {
        file = new File(dir, FILE);
        file3 = new File(dir, FILE3);
        load(file, pairs, 2);
        load(file3, triples, 3);
    }

    /**
     * Читает строки {@code слово<TAB>слово[<TAB>слово]<TAB>частота}.
     * columns — сколько слов в ключе (2 для пар, 3 для троек).
     */
    private static void load(File source, Map<String, Integer> target,
                             int columns) {
        if (!source.isFile()) return;
        InputStream in = null;
        try {
            in = new FileInputStream(source);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            String raw = new String(out.toByteArray(), StandardCharsets.UTF_8);
            for (String line : raw.split("\n")) {
                String[] parts = line.split("\t");
                if (parts.length != columns + 1) continue;
                StringBuilder k = new StringBuilder();
                boolean bad = false;
                for (int i = 0; i < columns; i++) {
                    String w = parts[i].trim();
                    if (w.isEmpty() || w.length() > MAX_WORD) {
                        bad = true;
                        break;
                    }
                    if (i > 0) k.append(SEP);
                    k.append(w);
                }
                if (bad) continue;
                int count;
                try {
                    count = Integer.parseInt(parts[columns].trim());
                } catch (NumberFormatException e) {
                    continue;
                }
                if (count > 0) target.put(k.toString(), count);
            }
        } catch (Exception ignored) {
            // битый файл не должен ломать подсказки
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
    }

    private static String key(String prev, String next) {
        return prev + SEP + next;
    }

    private static String key3(String prev2, String prev, String next) {
        return prev2 + SEP + prev + SEP + next;
    }

    /** Запомнить пару. Слова короче двух букв и цифры пропускаем. */
    synchronized void learn(String prev, String next) {
        if (learnPair(prev, next)) touch();
    }

    /** Запомнить тройку: контекст из двух слов точнее пары. */
    synchronized void learn(String prev2, String prev, String next) {
        boolean changed = learnPair(prev, next);
        String a = clean(prev2);
        String b = clean(prev);
        String c = clean(next);
        if (a != null && b != null && c != null && !b.equals(c)) {
            String k = key3(a, b, c);
            Integer old = triples.get(k);
            triples.put(k, old == null ? 1 : Math.min(9999, old + 1));
            if (triples.size() > LIMIT) pruneTriples();
            changed = true;
        }
        if (changed) touch();
    }

    private boolean learnPair(String prev, String next) {
        String a = clean(prev);
        String b = clean(next);
        if (a == null || b == null || a.equals(b)) return false;
        String k = key(a, b);
        Integer old = pairs.get(k);
        pairs.put(k, old == null ? 1 : Math.min(9999, old + 1));
        if (pairs.size() > LIMIT) prune();
        return true;
    }

    private void touch() {
        dirty = true;
        // Пишем не на каждом слове: файл небольшой, но лишние
        // обращения к диску во время быстрой печати не нужны.
        if (++dirtyCount >= 12) flush();
    }

    /** Сохранить накопленные пары (зовётся при закрытии клавиатуры). */
    synchronized void flush() {
        if (!dirty) return;
        dirty = false;
        dirtyCount = 0;
        save();
    }

    private static String clean(String raw) {
        if (raw == null) return null;
        String w = raw.toLowerCase(Locale.ROOT).trim();
        if (w.length() < 2 || w.length() > MAX_WORD) return null;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (!Character.isLetter(c) && c != '\'' && c != '-') return null;
        }
        return w;
    }

    /** Самые частые продолжения; свои пары важнее встроенных. */
    synchronized List<String> suggest(String prev, int limit) {
        return suggest(null, prev, limit);
    }

    /**
     * Продолжения с учётом двух предыдущих слов. Тройка точнее пары,
     * но если её нет — работает обычная пара и встроенные подсказки.
     */
    synchronized List<String> suggest(String prev2, String prev, int limit) {
        String b = clean(prev);
        if (b == null || limit <= 0) return Collections.emptyList();
        String a = clean(prev2);
        Map<String, Integer> score = contextScores(a, b);
        List<Map.Entry<String, Integer>> all = new ArrayList<>(score.entrySet());
        Collections.sort(all, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> x,
                                         Map.Entry<String, Integer> y) {
                int c = Integer.compare(y.getValue(), x.getValue());
                return c != 0 ? c : x.getKey().compareTo(y.getKey());
            }
        });
        Set<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, Integer> e : all) {
            out.add(e.getKey());
            if (out.size() >= limit) break;
        }
        return new ArrayList<>(out);
    }

    /**
     * Переставить уже найденные по префиксу слова так, чтобы продолжения
     * из контекста были выше. Исходный порядок сохраняется при равенстве.
     */
    synchronized List<String> rank(String prev2, String prev,
                                   List<String> candidates) {
        if (candidates == null || candidates.size() < 2) return candidates;
        String b = clean(prev);
        if (b == null) return candidates;
        final Map<String, Integer> score = contextScores(clean(prev2), b);
        List<String> out = new ArrayList<>(candidates);
        Collections.sort(out, new Comparator<String>() {
            @Override public int compare(String x, String y) {
                String a = clean(x);
                String b = clean(y);
                int sx = a == null ? 0 : score.getOrDefault(a, 0);
                int sy = b == null ? 0 : score.getOrDefault(b, 0);
                return Integer.compare(sy, sx);
            }
        });
        return out;
    }

    private Map<String, Integer> contextScores(String prev2, String prev) {
        Map<String, Integer> score = new HashMap<>();
        if (prev2 != null) {
            String prefix = prev2 + SEP + prev + SEP;
            for (Map.Entry<String, Integer> e : triples.entrySet()) {
                String k = e.getKey();
                if (!k.startsWith(prefix)) continue;
                String next = k.substring(prefix.length());
                int n = e.getValue() + 3000;
                Integer old = score.get(next);
                if (old == null || old < n) score.put(next, n);
            }
        }
        String prefix = prev + SEP;
        for (Map.Entry<String, Integer> e : pairs.entrySet()) {
            String k = e.getKey();
            if (!k.startsWith(prefix)) continue;
            String next = k.substring(prefix.length());
            int n = e.getValue() + 1000;
            Integer old = score.get(next);
            if (old == null || old < n) score.put(next, n);
        }
        for (String[] pair : SEED) {
            if (!prev.equals(pair[0])) continue;
            if (!score.containsKey(pair[1])) score.put(pair[1], 1);
        }
        return score;
    }

    /** Оставить только верхние пары: файл не должен расти без предела. */
    private void prune() {
        prune(pairs);
    }

    private void pruneTriples() {
        prune(triples);
    }

    /** Оставить только верхние записи: файл не должен расти без предела. */
    private static void prune(Map<String, Integer> source) {
        List<Map.Entry<String, Integer>> all = new ArrayList<>(source.entrySet());
        Collections.sort(all, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> x,
                                         Map.Entry<String, Integer> y) {
                return Integer.compare(y.getValue(), x.getValue());
            }
        });
        Map<String, Integer> cut = new HashMap<>();
        for (int i = 0; i < all.size() && i < LIMIT * 3 / 4; i++) {
            Map.Entry<String, Integer> e = all.get(i);
            cut.put(e.getKey(), e.getValue());
        }
        source.clear();
        source.putAll(cut);
    }

    private synchronized void save() {
        save(file, pairs, 2);
        save(file3, triples, 3);
    }

    private static void save(File target, Map<String, Integer> source,
                             int columns) {
        StringBuilder b = new StringBuilder(source.size() * 20);
        for (Map.Entry<String, Integer> e : source.entrySet()) {
            String k = e.getKey();
            String[] parts = k.split(String.valueOf(SEP));
            if (parts.length != columns) continue;
            for (String part : parts) b.append(part).append('\t');
            b.append(e.getValue()).append('\n');
        }
        OutputStream out = null;
        File temp = new File(target.getParentFile(), target.getName() + ".tmp");
        try {
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            out = new FileOutputStream(temp);
            out.write(b.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
            out = null;
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            if (!temp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        } catch (Exception ignored) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        } finally {
            if (out != null) try { out.close(); } catch (Exception ignored) { }
        }
    }

    synchronized void clear() {
        pairs.clear();
        triples.clear();
        dirty = false;
        dirtyCount = 0;
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        //noinspection ResultOfMethodCallIgnored
        file3.delete();
    }

    synchronized int size() {
        return pairs.size() + triples.size();
    }

    synchronized int pairSize() {
        return pairs.size();
    }

    synchronized int tripleSize() {
        return triples.size();
    }
}
