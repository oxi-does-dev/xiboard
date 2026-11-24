package ru.oxi.xiboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Раскладки: только данные, без Android и отрисовки.
 * Проверяются JVM-тестами.
 */
final class KeyboardLayout {

    static final int PAGE_LETTERS = 0;
    static final int PAGE_SYMBOLS = 1;
    static final int PAGE_EMOJI = 2;

    static final int A_CHAR = 1;
    static final int A_SHIFT = 2;
    static final int A_BACKSPACE = 3;
    static final int A_ENTER = 4;
    static final int A_SPACE = 5;
    static final int A_LANG = 6;
    static final int A_SYMBOLS = 7;
    static final int A_ABC = 8;
    static final int A_EMOJI = 9;

    static final int ICON_NONE = 0;
    static final int ICON_EMOJI = 1;

    private static final String RU_1 = "йцукенгшщзхъ";
    private static final String RU_2 = "фывапролджэ";
    private static final String RU_3 = "ячсмитьбю";
    private static final String[] EN = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};

    private static final String[] EMOJI = {
            "\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0D", "\uD83D\uDE0E",
            "\uD83E\uDD14", "\uD83D\uDE05", "\uD83D\uDE22", "\uD83D\uDE21",
            "\uD83D\uDC4D", "\uD83D\uDC4F", "\uD83D\uDE4F", "\uD83D\uDCAA",
            "\uD83D\uDD25", "\u2728", "\uD83C\uDF89", "\u2764\uFE0F",
            "\uD83D\uDE4C", "\uD83E\uDD1D", "\uD83D\uDC40", "\uD83D\uDC80",
            "\uD83E\uDD16", "\uD83D\uDE80", "\u2615", "\uD83C\uDF55",
            "\uD83C\uDF19", "\u2B50", "\u2705", "\u274C",
            "\uD83D\uDC99", "\uD83E\uDD0D", "\uD83D\uDE34", "\uD83E\uDD73"
    };

    static final class Key {
        final String label;
        final String output;
        final int action;
        final float weight;
        final String longLabel;
        final String longOutput;
        final int icon;

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon) {
            this.action = action;
            this.label = label == null ? "" : label;
            this.output = output == null ? "" : output;
            this.weight = weight;
            this.longLabel = longLabel;
            this.longOutput = longOutput;
            this.icon = icon;
        }
    }

    private KeyboardLayout() {
    }

    static List<List<Key>> rows(String lang, int page, boolean shift,
                                boolean numberRow, String enterLabel) {
        if (page == PAGE_SYMBOLS) return symbols(enterLabel);
        if (page == PAGE_EMOJI) return emoji(enterLabel);
        return letters(lang, shift, numberRow, enterLabel);
    }

    private static List<List<Key>> letters(String lang, boolean shift,
                                           boolean numberRow, String enterLabel) {
        boolean ru = "ru".equals(lang);
        List<List<Key>> rows = new ArrayList<>();

        if (numberRow) rows.add(digits(shift));

        if (ru) {
            rows.add(letterRow(RU_1, shift, true));
            rows.add(letterRow(RU_2, shift, false));
        } else {
            rows.add(letterRow(EN[0], shift, false));
            rows.add(letterRow(EN[1], shift, false));
        }

        List<Key> third = new ArrayList<>();
        third.add(new Key(A_SHIFT, "\u2191", "", 1.4f, null, null, ICON_NONE));
        if (ru) third.addAll(letterRow(RU_3, shift, false));
        else third.addAll(letterRow(EN[2], shift, false));
        third.add(new Key(A_BACKSPACE, "\u2190", "", 1.4f, null, null, ICON_NONE));
        rows.add(third);

        List<Key> controls = new ArrayList<>();
        controls.add(new Key(A_SYMBOLS, "123", "", 1.2f, null, null, ICON_NONE));
        controls.add(new Key(A_LANG, ru ? "РУ" : "EN", "", 1.2f, null, null, ICON_NONE));
        controls.add(ch(",", 1f));
        controls.add(new Key(A_SPACE, "пробел", " ", 4.2f, null, null, ICON_NONE));
        controls.add(ch(".", 1f));
        controls.add(new Key(A_ENTER, label(enterLabel, "\u2192"), "",
                1.5f, null, null, ICON_NONE));
        rows.add(controls);
        return rows;
    }

    private static List<Key> letterRow(String letters, boolean shift, boolean ruFirst) {
        List<Key> row = new ArrayList<>();
        for (int i = 0; i < letters.length(); i++) {
            char c = letters.charAt(i);
            String label = String.valueOf(shift ? Character.toUpperCase(c) : c);
            String longLabel = null;
            String longOutput = null;
            if (ruFirst && c == '\u0435') {          // е -> ё
                longLabel = shift ? "Ё" : "ё";
                longOutput = longLabel;
            }
            row.add(new Key(A_CHAR, label, label, 1f,
                    longLabel, longOutput, ICON_NONE));
        }
        return row;
    }

    private static List<Key> digits(boolean shift) {
        String[] alt = {"!", "@", "#", "$", "%", "^", "&", "*", "(", ")"};
        List<Key> row = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String d = String.valueOf((i + 1) % 10);
            row.add(new Key(A_CHAR, d, d, 1f, alt[i], alt[i], ICON_NONE));
        }
        return row;
    }

    private static List<List<Key>> symbols(String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        rows.add(digits(false));

        List<Key> row2 = new ArrayList<>();
        String s2 = "@#$%&*-+()";
        for (int i = 0; i < s2.length(); i++) {
            String c = String.valueOf(s2.charAt(i));
            String ll = null, lo = null;
            if ("$".equals(c)) { ll = "€"; lo = "€"; }
            else if ("-".equals(c)) { ll = "—"; lo = "—"; }
            row2.add(new Key(A_CHAR, c, c, 1f, ll, lo, ICON_NONE));
        }
        rows.add(row2);

        List<Key> row3 = new ArrayList<>();
        String s3 = "[]{}<>/\\|~₽";
        for (int i = 0; i < s3.length(); i++) {
            String c = String.valueOf(s3.charAt(i));
            String ll = null, lo = null;
            if ("₽".equals(c)) { ll = "£"; lo = "£"; }
            row3.add(new Key(A_CHAR, c, c, 1f, ll, lo, ICON_NONE));
        }
        rows.add(row3);

        List<Key> row4 = new ArrayList<>();
        String[] s4 = {".", ",", ":", ";", "!", "?", "\"", "'", "№", "…"};
        String[] alt4 = {"…", ";", "·", ":", "¡", "¿", "«", "»", "§", "°"};
        for (int i = 0; i < s4.length; i++) {
            row4.add(new Key(A_CHAR, s4[i], s4[i], 1f, alt4[i], alt4[i], ICON_NONE));
        }
        rows.add(row4);

        List<Key> controls = new ArrayList<>();
        controls.add(new Key(A_ABC, "АБВ", "", 1.2f, null, null, ICON_NONE));
        controls.add(new Key(A_EMOJI, "", "", 1.1f, null, null, ICON_EMOJI));
        controls.add(new Key(A_SPACE, "пробел", " ", 3.2f, null, null, ICON_NONE));
        controls.add(new Key(A_BACKSPACE, "\u2190", "", 1.3f, null, null, ICON_NONE));
        controls.add(new Key(A_ENTER, label(enterLabel, "\u2192"), "",
                1.3f, null, null, ICON_NONE));
        rows.add(controls);
        return rows;
    }

    private static List<List<Key>> emoji(String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        for (int r = 0; r < 4; r++) {
            List<Key> row = new ArrayList<>();
            for (int c = 0; c < 8; c++) {
                String e = EMOJI[r * 8 + c];
                row.add(new Key(A_CHAR, e, e, 1f, null, null, ICON_NONE));
            }
            rows.add(row);
        }

        List<Key> controls = new ArrayList<>();
        controls.add(new Key(A_ABC, "АБВ", "", 1.4f, null, null, ICON_NONE));
        controls.add(new Key(A_SPACE, "пробел", " ", 4.5f, null, null, ICON_NONE));
        controls.add(new Key(A_BACKSPACE, "\u2190", "", 1.4f, null, null, ICON_NONE));
        controls.add(new Key(A_ENTER, label(enterLabel, "\u2192"), "",
                1.4f, null, null, ICON_NONE));
        rows.add(controls);
        return rows;
    }

    private static Key ch(String label, float weight) {
        return new Key(A_CHAR, label, label, weight, null, null, ICON_NONE);
    }

    private static String label(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    /** Для тестов и отладки: все буквы страницы, включая длинные нажатия. */
    static String lettersOf(List<List<Key>> rows) {
        StringBuilder b = new StringBuilder();
        for (List<Key> row : rows) {
            for (Key k : row) {
                if (k.action == A_CHAR && k.label.length() == 1
                        && Character.isLetter(k.label.charAt(0))) {
                    b.append(k.label.toLowerCase(Locale.ROOT));
                }
            }
        }
        return b.toString();
    }
}
