package ru.oxi.xiboard;

/** Приведение распознанной речи к нормальному виду: пробелы, регистр, знаки. */
final class VoiceText {

    private VoiceText() {
    }

    /** Голосовая команда «удали последнее слово» и её варианты. */
    static boolean isDeleteWordCommand(String raw) {
        if (raw == null) return false;
        String s = raw.trim().toLowerCase(java.util.Locale.ROOT)
                .replaceAll("\\s+", " ");
        while (s.endsWith(".") || s.endsWith("!") || s.endsWith("?")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s.matches("(удали|убери|сотри|стереть)\\s+(последнее\\s+)?слово");
    }

    /**
     * Убирает лишние пробелы, превращает голосовые команды пунктуации
     * в знаки и ставит заглавную после знаков. Слова «точка» и
     * «запятая» без «поставь» не трогаем: они бывают обычными словами.
     */
    static String tidy(String raw) {
        if (raw == null) return "";
        String text = raw.trim().replaceAll("\\s+", " ");
        // Сначала длинные команды, чтобы «точка» не съела «точка с запятой».
        text = text.replaceAll("(?iu)\\s*поставь\\s+точку\\s+с\\s+запятой", ";");
        text = text.replaceAll("(?iu)\\s*поставь\\s+вопросительный\\s+знак", "?");
        text = text.replaceAll("(?iu)\\s*поставь\\s+восклицательный\\s+знак", "!");
        text = text.replaceAll("(?iu)\\s*поставь\\s+запятую", ",");
        text = text.replaceAll("(?iu)\\s*поставь\\s+точку", ".");
        text = text.replaceAll("(?iu)\\s*поставь\\s+двоеточие", ":");
        text = text.replaceAll("(?iu)\\s+точка\\s+с\\s+запятой", ";");
        text = text.replaceAll("(?iu)\\s+вопросительный\\s+знак", "?");
        text = text.replaceAll("(?iu)\\s+восклицательный\\s+знак", "!");
        text = text.replaceAll("(?iu)\\s+многоточие", "\u2026");
        text = text.replaceAll("(?iu)\\s+двоеточие", ":");
        text = text.replaceAll("(?iu)\\s+запятая", ",");
        text = text.replaceAll("(?iu)\\s+тире", " \u2014 ");
        text = text.replaceAll("(?iu)\\s+открыть\\s+кавычки", " \u00ab");
        text = text.replaceAll("(?iu)\\s+закрыть\\s+кавычки", "\u00bb");
        text = text.replaceAll("(?iu)\\s*с\\s+большой\\s+буквы\\s*", " \uE000");
        text = text.replaceAll("(?iu)\\s+новый\\s+абзац", "\n\n");
        text = text.replaceAll("(?iu)\\s+новая\\s+строка", "\n");
        text = text.replaceAll("(?iu)\\s+с\\s+новой\\s+строки", "\n");
        text = text.replaceAll("[ \\t]*\\n[ \\t]*", "\n");
        text = text.replaceAll("\\n{3,}", "\n\n");
        text = text.replaceAll("\\s+([,.;:!?\u2026\u00bb])", "$1");
        text = text.replaceAll("([\u00ab(])\\s+", "$1");
        text = text.replaceAll("\\s+\\u2014\\s+", " \u2014 ");
        text = text.trim();

        StringBuilder out = new StringBuilder(text.length());
        boolean cap = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\uE000') {
                cap = true;
                continue;
            }
            if (cap && Character.isLetter(c)) {
                c = Character.toUpperCase(c);
                cap = false;
            } else if (c == '.' || c == '!' || c == '?' || c == '\n'
                    || c == '\u2026') {
                cap = true;
            }
            out.append(c);
        }
        return out.toString().trim();
    }
}
