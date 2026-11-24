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

    /** Курсор стоит в начале предложения — пора включить заглавную. */
    static boolean sentenceStart(CharSequence before) {
        if (before == null) return true;
        int i = before.length() - 1;
        while (i >= 0 && before.charAt(i) == ' ') i--;
        if (i < 0) return true;
        char c = before.charAt(i);
        return c == '\n' || c == '.' || c == '!' || c == '?'
                || c == '\u2026' || c == ':' || c == ';';
    }

    static boolean endsSentence(String s) {
        if (s == null || s.isEmpty()) return false;
        char c = s.charAt(s.length() - 1);
        return c == '.' || c == '!' || c == '?' || c == '\u2026';
    }
}
