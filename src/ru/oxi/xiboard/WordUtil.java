package ru.oxi.xiboard;

import java.util.Locale;

/** Текстовые функции без Android. */
final class WordUtil {

    private WordUtil() {
    }

    static boolean isWordChar(char c) {
        return Character.isLetter(c) || c == '\'' || c == '\u2019' || c == '-';
    }

    /** Последнее слово перед курсором. Длиннее 40 символов не бывает. */
    static String wordBefore(CharSequence before) {
        if (before == null) return "";
        int end = before.length();
        int start = end;
        while (start > 0 && isWordChar(before.charAt(start - 1))) start--;
        if (end - start > 40) start = end - 40;
        return before.subSequence(start, end).toString();
    }

    static String normalize(String word) {
        if (word == null) return "";
        String s = word.toLowerCase(Locale.ROOT);
        s = s.replace('\u0451', '\u0435');   // ё -> е
        s = s.replace('\u2019', '\'');       // ’ -> '
        return s;
    }

    private static final String GREEK_ACCENTED = "άέήίόύώϊϋΐΰ";
    private static final String GREEK_PLAIN    = "αεηιουωιυιυ";

    /**
     * Ключ для словаря: нижний регистр, греческие ударения и диерезис
     * сняты, конечная сигма ς приведена к σ. Буква ё не трогается —
     * иначе русские слова с ё и е склеиваются.
     */
    static String fold(String word) {
        if (word == null) return "";
        String s = word.toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        StringBuilder b = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char r = c;
            if (c == '\u03C2') {
                r = '\u03C3';                       // ς -> σ
            } else {
                int k = GREEK_ACCENTED.indexOf(c);
                if (k >= 0) r = GREEK_PLAIN.charAt(k);
            }
            if (b == null) {
                if (r == c) continue;
                b = new StringBuilder(s.length());
                b.append(s, 0, i);
            }
            b.append(r);
        }
        return b == null ? s : b.toString();
    }

    static boolean isGreek(String s) {
        boolean any = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= '\u0370' && c <= '\u03FF')
                    || (c >= '\u1F00' && c <= '\u1FFF')) {
                any = true;
            } else if (Character.isLetter(c)) {
                return false;
            }
        }
        return any;
    }

    /** Конечная сигма: слово перед пробелом или знаком кончается на ς. */
    static String finalSigma(String word) {
        if (word == null || word.isEmpty()) return word;
        int n = word.length();
        if (word.charAt(n - 1) == '\u03C3') {
            return word.substring(0, n - 1) + '\u03C2';
        }
        return word;
    }

    static boolean hasLetter(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    static boolean isCyrillic(String s) {
        boolean any = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0400' && c <= '\u04FF') any = true;
            else if (Character.isLetter(c)) return false;
        }
        return any;
    }

    static boolean isAsciiWord(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' || c == '-') continue;
            if (c < 'a' || c > 'z') return false;
        }
        return !s.isEmpty();
    }

    /** Подогнать слово из словаря под регистр набранного: Прив -> Привет. */
    static String applyCase(String typed, String word) {
        if (word == null || word.isEmpty()) return "";
        if (typed == null || typed.isEmpty()) return word;

        boolean allUpper = true;
        int letters = 0;
        for (int i = 0; i < typed.length(); i++) {
            char c = typed.charAt(i);
            if (!Character.isLetter(c)) continue;
            letters++;
            if (Character.isLowerCase(c)) allUpper = false;
        }
        if (letters >= 2 && allUpper) {
            return word.toUpperCase(Locale.ROOT);
        }
        if (Character.isUpperCase(typed.charAt(0))) {
            return Character.toUpperCase(word.charAt(0)) + word.substring(1);
        }
        return word;
    }

    /**
     * Заглавная после пробела. Решение принимается по тексту ДО пробела:
     * в полях, где getTextBeforeCursor возвращает пустоту, иначе заглавная
     * включалась бы после каждого пробела.
     */
    static boolean capAfterSpace(String before, boolean doubled,
                                 boolean shiftWasOn) {
        String b = before == null ? "" : before;
        boolean noText = b.trim().isEmpty();
        return doubled || (!noText && sentenceStart(b))
                || (noText && shiftWasOn);
    }

    /** Курсор стоит в начале предложения — пора включить заглавную. */
    static boolean sentenceStart(CharSequence before) {
        if (before == null) return true;
        int i = before.length() - 1;
        // Пробелы и табуляция перед курсором не меняют контекст.
        while (i >= 0) {
            char c = before.charAt(i);
            if (c != ' ' && c != '\t' && c != '\u00A0') break;
            i--;
        }
        // Закрывающая кавычка или скобка после знака: «Привет!» → начало.
        while (i >= 0 && isClosing(before.charAt(i))) {
            i--;
            while (i >= 0) {
                char c = before.charAt(i);
                if (c != ' ' && c != '\t' && c != '\u00A0') break;
                i--;
            }
        }
        if (i < 0) return true;
        char c = before.charAt(i);
        return c == '\n' || c == '\r' || c == '.' || c == '!'
                || c == '?' || c == '\u2026' || c == ':' || c == ';';
    }

    private static boolean isClosing(char c) {
        return c == '"' || c == '\'' || c == '\u2019' || c == '\u201D'
                || c == '\u00BB' || c == ')' || c == ']' || c == '}';
    }

    static boolean endsSentence(String s) {
        if (s == null || s.isEmpty()) return false;
        char c = s.charAt(s.length() - 1);
        return c == '.' || c == '!' || c == '?' || c == '\u2026';
    }

    /**
     * Не трогаем автозаменой имена, аббревиатуры и слова с заглавной
     * не в начале предложения: «Максим», «ПРИВЕТ», «iPhone».
     * В начале предложения заглавная — обычное дело, такое слово
     * исправлять можно.
     */
    static boolean keepAsTyped(String word, boolean sentenceStart) {
        if (word == null || word.isEmpty()) return false;
        boolean upper = false;
        boolean lower = false;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isUpperCase(c)) upper = true;
            else if (Character.isLowerCase(c)) lower = true;
        }
        if (!upper) return false;
        if (!lower) return true;
        return !sentenceStart;
    }
}
