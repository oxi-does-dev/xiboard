package ru.oxi.xiboard;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Названия стран: устаревшие и короткие формы, а также опечатки.
 *
 * <p>Файл-ассет устроен просто: каноническое имя, затем через табуляцию
 * старые/короткие варианты. «!» перед словом означает, что исправлять
 * его можно только с заглавной буквы: иначе «turkey» — это птица,
 * а «того» — обычное местоимение.</p>
 */
final class CountryNames {

    static final class Fix {
        final String oldText;
        final String newText;

        Fix(String oldText, String newText) {
            this.oldText = oldText;
            this.newText = newText;
        }

        boolean changed() {
            return oldText != null && !oldText.equals(newText);
        }
    }

    private static final class Entry {
        final String key;
        final String canonical;
        final boolean ambiguous;

        Entry(String key, String canonical, boolean ambiguous) {
            this.key = key;
            this.canonical = canonical;
            this.ambiguous = ambiguous;
        }
    }

    private static final class Phrase {
        final String text;
        final String key;
        final String canonical;
        final boolean ambiguous;
        final int words;

        Phrase(String text, String key, String canonical, boolean ambiguous) {
            this.text = text;
            this.key = key;
            this.canonical = canonical;
            this.ambiguous = ambiguous;
            this.words = countWords(key);
        }
    }

    private static final class Token {
        final String text;
        final boolean ambiguous;

        Token(String text, boolean ambiguous) {
            this.text = text;
            this.ambiguous = ambiguous;
        }
    }

    private final Map<String, Entry> exact = new HashMap<>();
    private final Map<String, List<Phrase>> byLast = new HashMap<>();
    private final List<Entry> fuzzy = new ArrayList<>();
    private final Set<String> conflicts = new HashSet<>();

    private CountryNames() {
    }

    static CountryNames load(Context ctx, String asset) {
        List<String> lines = new ArrayList<>();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open(asset), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) lines.add(line);
        } catch (Exception ignored) {
            // без таблицы стран клавиатура работает как раньше
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) { }
        }
        return parse(lines);
    }

    static CountryNames parse(List<String> lines) {
        CountryNames table = new CountryNames();
        for (String raw : lines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split("\t");
            Token canonical = token(parts[0]);
            if (canonical.text.isEmpty()) continue;
            table.add(canonical.text, canonical.text, canonical.ambiguous);
            for (int i = 1; i < parts.length; i++) {
                Token alias = token(parts[i]);
                if (alias.text.isEmpty()) continue;
                table.add(alias.text, canonical.text, alias.ambiguous);
            }
        }
        table.finish();
        return table;
    }

    private static Token token(String raw) {
        String s = raw == null ? "" : raw.trim();
        boolean ambiguous = s.startsWith("!");
        if (ambiguous) s = s.substring(1).trim();
        return new Token(s, ambiguous);
    }

    /**
     * Если короткая форма — начало официальной («Bosnia» → «Bosnia and
     * Herzegovina»), вернуть недостающие слова. Иначе null.
     */
    static String[] expandedTail(String oldText, String newText) {
        if (oldText == null || newText == null) return null;
        if (oldText.isEmpty() || newText.length() <= oldText.length()) return null;
        if (!newText.regionMatches(true, 0, oldText, 0, oldText.length())) return null;
        if (newText.charAt(oldText.length()) != ' ') return null;
        String rest = newText.substring(oldText.length() + 1).trim();
        if (rest.isEmpty()) return null;
        return rest.split("\\s+");
    }

    private void add(String token, String canonical, boolean ambiguous) {
        String key = fold(token);
        if (key.isEmpty()) return;
        if (key.indexOf(' ') >= 0) {
            Phrase p = new Phrase(token, key, canonical, ambiguous);
            String last = lastWord(key);
            List<Phrase> list = byLast.get(last);
            if (list == null) {
                list = new ArrayList<>();
                byLast.put(last, list);
            }
            list.add(p);
            return;
        }
        Entry old = exact.get(key);
        if (old == null) {
            exact.put(key, new Entry(key, canonical, ambiguous));
        } else if (!old.canonical.equals(canonical)) {
            conflicts.add(key);
        } else if (ambiguous && !old.ambiguous) {
            exact.put(key, new Entry(key, canonical, true));
        }
    }

    private void finish() {
        for (Entry e : exact.values()) {
            if (conflicts.contains(e.key)) continue;
            if (!lettersOnly(e.key)) continue;
            fuzzy.add(e);
        }
        Comparator<Phrase> order = new Comparator<Phrase>() {
            @Override public int compare(Phrase a, Phrase b) {
                int x = Integer.compare(b.words, a.words);
                if (x != 0) return x;
                return Integer.compare(b.text.length(), a.text.length());
            }
        };
        for (List<Phrase> list : byLast.values()) {
            Collections.sort(list, order);
        }
    }

    /**
     * Исправить слово или фразу прямо перед курсором.
     *
     * @param before весь текст перед курсором (хотя бы последние 60 символов)
     * @param word   последнее слово перед курсором
     * @param known  слово уже есть в словаре — тогда опечатку не угадываем
     */
    Fix fix(String before, String word, boolean known) {
        if (before == null || word == null || word.isEmpty()) return null;

        String wk = fold(word);
        List<Phrase> phrases = byLast.get(wk);
        if (phrases != null) {
            for (Phrase p : phrases) {
                if (p.words > countWords(before)) continue;
                String oldText = suffixWords(before, p.words);
                if (oldText.isEmpty() || !fold(oldText).equals(p.key)) continue;
                if (p.ambiguous && isLowerStart(oldText)) {
                    return new Fix(oldText, oldText);
                }
                return new Fix(oldText, applyCase(oldText, p.canonical));
            }
        }

        String key = fold(word);
        if (conflicts.contains(key)) return null;
        Entry exactEntry = exact.get(key);
        if (exactEntry != null) {
            if (exactEntry.ambiguous && isLowerStart(word)) {
                // Не трогаем «turkey»/«того», но и обычной автозамене
                // не даём превратить «mali» в «mail» или «niger» в мусор.
                return new Fix(word, word);
            }
            return new Fix(word, applyCase(word, exactEntry.canonical));
        }

        if (known || word.length() < 5 || !lettersOnly(word)) return null;
        boolean cyrillic = WordUtil.isCyrillic(key);
        if (cyrillic && !Character.isUpperCase(word.charAt(0))) return null;

        int max = key.length() >= 9 ? 2 : 1;
        Entry best = null;
        int bestDistance = max + 1;
        boolean tie = false;
        for (Entry candidate : fuzzy) {
            if (conflicts.contains(candidate.key)) continue;
            if (candidate.ambiguous && isLowerStart(word)) continue;
            if (candidate.key.charAt(0) != key.charAt(0)) continue;
            if (Math.abs(candidate.key.length() - key.length()) > max) continue;
            if (cyrillic && !cyrillicEndingAllowed(key, candidate.key)) continue;
            int d = distance(key, candidate.key, max);
            if (d > max) continue;
            if (d < bestDistance) {
                bestDistance = d;
                best = candidate;
                tie = false;
            } else if (d == bestDistance && best != null
                    && !best.canonical.equals(candidate.canonical)) {
                tie = true;
            }
        }
        if (best == null || tie) return null;
        return new Fix(word, applyCase(word, best.canonical));
    }

    /**
     * Русские падежи не должны превращаться в именительный: «Голландии»
     * и «Филиппин» — нормальные формы, а не опечатки. Поэтому последняя
     * буква должна совпадать; исключение — только потерянная последняя
     * буква у слов на -а/-я/-й («Германи» → «Германия»).
     */
    private static boolean cyrillicEndingAllowed(String typed, String candidate) {
        char a = typed.charAt(typed.length() - 1);
        char b = candidate.charAt(candidate.length() - 1);
        if (a == b) return true;
        return candidate.length() == typed.length() + 1
                && candidate.startsWith(typed)
                && "аяй".indexOf(b) >= 0;
    }

    private static String applyCase(String typed, String canonical) {
        if (isAllUpper(typed)) {
            return canonical.toUpperCase(Locale.ROOT);
        }
        return canonical;
    }

    private static boolean isAllUpper(String s) {
        boolean letter = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isLetter(c)) continue;
            letter = true;
            if (Character.isLowerCase(c)) return false;
        }
        return letter && s.length() > 1;
    }

    private static boolean isLowerStart(String s) {
        return s != null && !s.isEmpty() && Character.isLowerCase(s.charAt(0));
    }

    private static boolean lettersOnly(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isLetter(s.charAt(i))) return false;
        }
        return true;
    }

    private static int countWords(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 0;
        boolean word = false;
        for (int i = 0; i < s.length(); i++) {
            boolean space = Character.isWhitespace(s.charAt(i));
            if (!space && !word) {
                n++;
                word = true;
            } else if (space) {
                word = false;
            }
        }
        return n;
    }

    /** Последние {@code words} слов текста, включая разделители между ними. */
    private static String suffixWords(String text, int words) {
        int pos = text.length();
        for (int i = 0; i < words; i++) {
            while (pos > 0 && !WordUtil.isWordChar(text.charAt(pos - 1))) pos--;
            while (pos > 0 && WordUtil.isWordChar(text.charAt(pos - 1))) pos--;
        }
        return text.substring(pos);
    }

    private static String lastWord(String s) {
        int end = s.length();
        int start = end;
        while (start > 0 && !WordUtil.isWordChar(s.charAt(start - 1))) start--;
        end = start;
        while (start > 0 && WordUtil.isWordChar(s.charAt(start - 1))) start--;
        return s.substring(start, end);
    }

    /** Нижний регистр, ё → е, диакритика латиницы снята. */
    static String fold(String raw) {
        if (raw == null) return "";
        String s = WordUtil.normalize(raw).trim();
        StringBuilder b = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char r = latin(c);
            if (b != null) {
                b.append(r);
            } else if (r != c) {
                b = new StringBuilder(s.length());
                b.append(s, 0, i);
                b.append(r);
            }
        }
        return b == null ? s : b.toString();
    }

    private static char latin(char c) {
        switch (c) {
            case 'ü': return 'u';
            case 'ö': return 'o';
            case 'ä': return 'a';
            case 'ß': return 's';
            case 'é': case 'è': case 'ê': case 'ë': return 'e';
            case 'á': case 'à': case 'â': case 'ã': case 'å': return 'a';
            case 'í': case 'ì': case 'î': case 'ï': return 'i';
            case 'ó': case 'ò': case 'ô': case 'õ': case 'ø': return 'o';
            case 'ú': case 'ù': case 'û': return 'u';
            case 'ç': return 'c';
            case 'ñ': return 'n';
            case 'ý': case 'ÿ': return 'y';
            case 'æ': return 'a';
            case 'œ': return 'o';
            case 'đ': case 'ð': return 'd';
            case 'þ': return 't';
            case 'ł': return 'l';
            default: return c;
        }
    }

    /** Расстояние Дамерау–Левенштейна с ранним отсечением по {@code max}. */
    private static int distance(String a, String b, int max) {
        int n = a.length();
        int m = b.length();
        if (Math.abs(n - m) > max) return max + 1;
        if (n == 0) return m;
        if (m == 0) return n;
        int[] prev2 = null;
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(cur[j - 1] + 1,
                        Math.min(prev[j] + 1, prev[j - 1] + cost));
                if (i > 1 && j > 1
                        && a.charAt(i - 1) == b.charAt(j - 2)
                        && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, prev2[j - 2] + 1);
                }
                cur[j] = v;
            }
            int[] swap = prev2;
            prev2 = prev;
            prev = cur;
            cur = swap == null ? new int[m + 1] : swap;
        }
        return prev[m];
    }
}
