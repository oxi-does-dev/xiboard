package ru.oxi.xiboard;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Умное переключение раскладок: если слово набрано не в той раскладке,
 * переводим его по тем же физическим клавишам в другую включённую
 * раскладку. Например, «ghbdtn» → «привет», «руддщ» → «hello».
 * Без Android, чтобы проверяться JVM-тестами.
 */
final class LayoutSwitch {

    /** Проверка, есть ли слово в словаре (передаётся из Words). */
    interface Known {
        boolean known(String text);
    }

    static final class Result {
        final String lang;
        final String text;

        Result(String lang, String text) {
            this.lang = lang;
            this.text = text;
        }
    }

    // Физические ряды клавиатуры: ` и три буквенных ряда с пунктуацией.
    private static final String[] POS_EN = {
            "`", "qwertyuiop[]", "asdfghjkl;'", "zxcvbnm,./"
    };
    private static final String[] POS_RU = {
            "ё", "йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю."
    };

    private static final Map<Character, Character> EN_TO_RU =
            rowMap(POS_EN, POS_RU);
    private static final Map<Character, Character> RU_TO_EN =
            rowMap(POS_RU, POS_EN);

    private LayoutSwitch() {
    }

    private static Map<Character, Character> rowMap(String[] from,
                                                    String[] to) {
        Map<Character, Character> map = new HashMap<>();
        for (int r = 0; r < from.length && r < to.length; r++) {
            String a = from[r];
            String b = to[r];
            int n = Math.min(a.length(), b.length());
            for (int i = 0; i < n; i++) {
                map.put(a.charAt(i), b.charAt(i));
            }
        }
        return map;
    }

    /** Семейство физической раскладки; null — для неё переключение не считаем. */
    private static String family(String lang) {
        if ("ru".equals(lang)) return "ru";
        if ("en".equals(lang) || "en_ycuken".equals(lang)) return "en";
        return null;
    }

    private static Map<Character, Character> mapFor(String from, String to) {
        String a = family(from);
        String b = family(to);
        if (a == null || b == null || a.equals(b)) return null;
        if ("en".equals(a) && "ru".equals(b)) return EN_TO_RU;
        if ("ru".equals(a) && "en".equals(b)) return RU_TO_EN;
        return null;
    }

    /**
     * Перевести слово из раскладки from в раскладку to по тем же клавишам.
     * Регистр сохраняется. null — если раскладки не поддерживаются или
     * в слове есть символ, которого нет на этих клавишах.
     */
    static String translate(String word, String from, String to) {
        if (word == null || word.isEmpty()) return null;
        Map<Character, Character> map = mapFor(from, to);
        if (map == null) return null;
        StringBuilder out = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char original = word.charAt(i);
            boolean upper = Character.isUpperCase(original);
            char lower = Character.toLowerCase(original);
            Character target = map.get(lower);
            if (target == null) {
                // Знак, которого нет в схеме (например, дефис): оставляем
                // как есть, только если он не буква.
                if (Character.isLetter(original)) return null;
                out.append(original);
                continue;
            }
            if (Character.isLetter(target)) {
                if (upper) target = Character.toUpperCase(target);
            } else if (upper) {
                // На физической клавише с буквой в другой раскладке стоит
                // знак: верхний регистр для него не предусмотрен.
                return null;
            }
            out.append(target);
        }
        return out.toString();
    }

    /**
     * Найти исправление для только что набранного слова: текущее слово
     * не известно словарю, а переведённое по клавишам — известно.
     * Короткие слова (до 3 букв) не трогаем, чтобы не путать предлоги.
     */
    static Result fix(String word, String currentLang, List<String> enabled,
                      Known known) {
        if (word == null || enabled == null || known == null) return null;
        if (word.length() < 3 || currentLang == null) return null;
        if (known.known(word)) return null;
        String fromFamily = family(currentLang);
        if (fromFamily == null) return null;
        for (String candidate : enabled) {
            if (candidate == null || candidate.equals(currentLang)) continue;
            String toFamily = family(candidate);
            if (toFamily == null || toFamily.equals(fromFamily)) continue;
            String mapped = translate(word, currentLang, candidate);
            if (mapped == null || mapped.equals(word)) continue;
            if (known.known(mapped)) return new Result(candidate, mapped);
        }
        return null;
    }
}
