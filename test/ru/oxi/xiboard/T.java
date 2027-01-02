package ru.oxi.xiboard;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;


public class T {
    static int fails = 0;
    static void ok(boolean c, String name) {
        System.out.println((c ? "ok   " : "FAIL ") + name);
        if (!c) fails++;
    }
    static List<KeyboardLayout.Key> flat(List<List<KeyboardLayout.Key>> rows) {
        List<KeyboardLayout.Key> all = new ArrayList<>();
        for (List<KeyboardLayout.Key> r : rows) all.addAll(r);
        return all;
    }
    static boolean hasAction(List<List<KeyboardLayout.Key>> rows, int action) {
        for (KeyboardLayout.Key k : flat(rows)) if (k.action == action) return true;
        return false;
    }
    static String labels(List<KeyboardLayout.Key> row) {
        StringBuilder b = new StringBuilder();
        for (KeyboardLayout.Key k : row) b.append(k.label).append('|');
        return b.toString();
    }
    static KeyboardLayout.Key key(List<List<KeyboardLayout.Key>> rows,
                                  String label) {
        for (KeyboardLayout.Key k : flat(rows)) {
            if (label.equals(k.label)) return k;
        }
        return null;
    }
    static boolean contains(String[] values, String value) {
        if (values == null) return false;
        for (String v : values) if (value.equals(v)) return true;
        return false;
    }
    static boolean bottomHas(List<List<KeyboardLayout.Key>> rows, int action) {
        if (rows == null || rows.isEmpty()) return false;
        for (KeyboardLayout.Key k : rows.get(rows.size() - 1)) {
            if (k.action == action) return true;
        }
        return false;
    }

    // --- геометрия свайпа на «ЯШЕРТЫ»: ряды 11 / 11 / 9 клавиш.
    static final String[] STUDENT = {
            "яшертыуиопэ", "асдфгчйклжщ", "зхцвбнмью"};
    static final float STUDENT_KH = 1.2f;
    static final float STUDENT_WIDE = 11f / 9f;

    static Map<Character, float[]> studentCenters() {
        Map<Character, float[]> out = new HashMap<>();
        for (int r = 0; r < STUDENT.length; r++) {
            float kw = r == 2 ? STUDENT_WIDE : 1f;
            for (int i = 0; i < STUDENT[r].length(); i++) {
                out.put(STUDENT[r].charAt(i), new float[]{
                        (i + 0.5f) * kw, (r + 0.5f) * STUDENT_KH});
            }
        }
        return out;
    }

    static char studentKeyAt(Map<Character, float[]> centers, float x, float y) {
        char best = 0;
        float bd = Float.MAX_VALUE;
        for (Map.Entry<Character, float[]> e : centers.entrySet()) {
            float[] p = e.getValue();
            float d = (p[0] - x) * (p[0] - x) + (p[1] - y) * (p[1] - y);
            if (d < bd) {
                bd = d;
                best = e.getKey();
            }
        }
        return best;
    }

    /** Путь пальца через центры слова с небольшим стартовым сдвигом и дугой. */
    static float[][] studentPath(String word) {
        Map<Character, float[]> centers = studentCenters();
        List<Float> px = new ArrayList<>();
        List<Float> py = new ArrayList<>();
        float[][] p = new float[word.length()][];
        for (int i = 0; i < word.length(); i++) {
            char c = WordUtil.fold(String.valueOf(word.charAt(i))).charAt(0);
            p[i] = centers.get(c);
            if (p[i] == null) return null;
        }
        for (int i = 0; i + 1 < p.length; i++) {
            float x0 = p[i][0], y0 = p[i][1];
            float x1 = p[i + 1][0], y1 = p[i + 1][1];
            if (i == 0) {
                x0 += 0.30f;
                y0 += 0.08f;
            }
            float d = (float) Math.hypot(x1 - x0, y1 - y0);
            int steps = Math.max(2, (int) Math.ceil(d / 0.08f));
            for (int s = i == 0 ? 0 : 1; s <= steps; s++) {
                float t = s / (float) steps;
                px.add(x0 + (x1 - x0) * t);
                py.add(y0 + (y1 - y0) * t
                        + (float) Math.sin(t * Math.PI) * 0.08f);
            }
        }
        float[] xs = new float[px.size()];
        float[] ys = new float[py.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = px.get(i);
            ys[i] = py.get(i);
        }
        return new float[][]{xs, ys};
    }

    static List<String> studentSwipe(WordList wl, Map<Character, float[]> centers,
                                     Map<String, Integer> user, String word) {
        float[][] path = studentPath(word);
        if (path == null) return new ArrayList<>();
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < path[0].length; i++) {
            char c = studentKeyAt(centers, path[0][i], path[1][i]);
            int n = letters.length();
            if (n > 0 && letters.charAt(n - 1) == c) continue;
            if (n >= 64) break;
            letters.append(c);
        }
        return wl.swipe(letters.toString(), 5, user,
                path[0], path[1], centers, STUDENT_KH);
    }
    public static void main(String[] args) throws Exception {
        // --- WordUtil
        ok(WordUtil.wordBefore("привет, мир").equals("мир"), "wordBefore берёт последнее слово");
        ok(WordUtil.wordBefore("дом ").isEmpty(), "после пробела слова нет");
        ok(WordUtil.wordBefore("don't").equals("don't"), "апостроф внутри слова");
        ok(WordUtil.normalize("Ёлка").equals("елка"), "ё нормализуется в е");
        ok(WordUtil.fold("είναι").equals("ειναι"), "греческие ударения снимаются");
        ok(WordUtil.fold("ς").equals("σ"), "конечная сигма сворачивается в σ");
        ok(WordUtil.finalSigma("λογοσ").equals("λογος"), "конец слова получает ς");
        ok(!WordUtil.capAfterSpace("привет", false, false),
                "после слова заглавная не включается");
        ok(WordUtil.capAfterSpace("привет.", false, false),
                "после точки заглавная включается");
        ok(!WordUtil.capAfterSpace("", false, false),
                "пустое поле не даёт заглавную после пробела");
        ok(WordUtil.capAfterSpace("", false, true),
                "заглавная в начале поля сохраняется");
        ok(WordUtil.capAfterSpace("", true, false),
                "двойной пробел включает заглавную");
        ok(WordUtil.applyCase("Прив", "привет").equals("Привет"), "Прив -> Привет");
        ok(WordUtil.applyCase("ПРИВ", "привет").equals("ПРИВЕТ"), "капс сохраняется");
        ok(WordUtil.applyCase("прив", "привет").equals("привет"), "строчные остаются");
        ok(WordUtil.sentenceStart("Привет. "), "после точки — начало");
        ok(WordUtil.sentenceStart(""), "пустое поле — начало");
        ok(WordUtil.sentenceStart("Привет\n"), "после Enter — начало");
        ok(!WordUtil.sentenceStart("Привет, "), "после запятой — не начало");
        ok(!WordUtil.sentenceStart("дом"), "посреди слова — не начало");
        ok(WordUtil.isWordChar('\'') && WordUtil.isWordChar('-'), "апостроф и дефис — часть слова");

        // --- раскладки
        List<List<KeyboardLayout.Key>> ru = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        ok(ru.size() == 4, "RU: 4 ряда без цифр");
        ok(KeyboardLayout.lettersOf(ru).equals("йцукенгшщзхъфывапролджэячсмитьбю"),
                "RU: все 32 буквы на месте");
        ok(hasAction(ru, KeyboardLayout.A_SHIFT), "RU: есть shift");
        ok(hasAction(ru, KeyboardLayout.A_BACKSPACE), "RU: есть backspace");
        ok(hasAction(ru, KeyboardLayout.A_SPACE), "RU: есть пробел");
        ok(hasAction(ru, KeyboardLayout.A_ENTER), "RU: есть Enter");
        ok(hasAction(ru, KeyboardLayout.A_LANG), "RU: есть смена языка");

        List<List<KeyboardLayout.Key>> ruCaps = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_LETTERS, true, false, "→");
        boolean allCaps = true;
        int capsLetters = 0;
        for (KeyboardLayout.Key k : flat(ruCaps)) {
            if (k.action != KeyboardLayout.A_CHAR || k.label.length() != 1) continue;
            if (!Character.isLetter(k.label.charAt(0))) continue;
            capsLetters++;
            if (!Character.isUpperCase(k.label.charAt(0))) allCaps = false;
        }
        ok(allCaps && capsLetters == 32, "shift делает все 32 буквы заглавными");

        List<List<KeyboardLayout.Key>> ruNum = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_LETTERS, false, true, "→");
        ok(ruNum.size() == 5, "RU: строка цифр добавляет ряд");
        StringBuilder digits = new StringBuilder();
        for (KeyboardLayout.Key k : ruNum.get(0)) if (k.action == KeyboardLayout.A_CHAR) digits.append(k.label);
        ok(digits.toString().equals("1234567890"), "цифры идут 1..0");

        boolean yo = false;
        for (KeyboardLayout.Key k : flat(ru)) {
            if ("е".equals(k.label) && "ё".equals(k.longOutput)) yo = true;
        }
        ok(yo, "долгое нажатие на е даёт ё");

        List<List<KeyboardLayout.Key>> en = KeyboardLayout.rows("en", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        ok(KeyboardLayout.lettersOf(en).length() == 26, "EN: 26 букв");

        List<List<KeyboardLayout.Key>> student = KeyboardLayout.rows(
                "ru_student", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        ok(KeyboardLayout.lettersOf(student).equals(
                "яшертыуиопэасдфгчйклжщзхцвбнмью"),
                "студенческая: 31 буква в порядке HeliBoard");
        ok(KeyboardLayout.hasDictionary("ru_student"),
                "студенческая: русский словарь");
        boolean studentYo = false, studentHard = false;
        for (KeyboardLayout.Key k : flat(student)) {
            if ("е".equals(k.label) && "ё".equals(k.longOutput)) studentYo = true;
            if ("ь".equals(k.label) && "ъ".equals(k.longOutput)) studentHard = true;
        }
        ok(studentYo && studentHard, "студенческая: ё и ъ на долгом нажатии");

        List<List<KeyboardLayout.Key>> yc = KeyboardLayout.rows(
                "en_ycuken", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        ok(KeyboardLayout.lettersOf(yc).length() == 26,
                "YCUKEN: 26 букв");
        int ycLast = 0;
        for (KeyboardLayout.Key k : yc.get(2)) {
            if (k.action == KeyboardLayout.A_CHAR) ycLast++;
        }
        ok(yc.get(0).size() == 12 && yc.get(1).size() == 11
                && ycLast == 10,
                "YCUKEN: ряды 12 / 11 / 10, как у ЙЦУКЕН");

        // Все страницы одной высоты: backspace — в конце последнего ряда
        // содержимого, нижний ряд без backspace и без кнопки эмодзи.
        int[] pages = {KeyboardLayout.PAGE_LETTERS, KeyboardLayout.PAGE_SYMBOLS,
                KeyboardLayout.PAGE_SYMBOLS2, KeyboardLayout.PAGE_EMOJI};
        for (boolean numberRow : new boolean[]{false, true}) {
            int expectedRows = KeyboardLayout.rows(
                    "ru", KeyboardLayout.PAGE_LETTERS, false, numberRow, "→").size();
            boolean sameHeight = true;
            for (int page : pages) {
                List<List<KeyboardLayout.Key>> pageRows = KeyboardLayout.rows(
                        "ru", page, false, numberRow, "→");
                if (pageRows.size() != expectedRows) sameHeight = false;

                List<KeyboardLayout.Key> bottom =
                        pageRows.get(pageRows.size() - 1);
                boolean bsOnBottom = false, emojiOnBottom = false;
                boolean hasEnter = false, enterFixed = false;
                for (KeyboardLayout.Key k : bottom) {
                    if (k.action == KeyboardLayout.A_BACKSPACE) bsOnBottom = true;
                    if (k.action == KeyboardLayout.A_EMOJI) emojiOnBottom = true;
                    if (k.action == KeyboardLayout.A_ENTER) {
                        hasEnter = true;
                        enterFixed = k.fixed == 48f;
                    }
                }
                ok(!bsOnBottom && !emojiOnBottom && hasEnter && enterFixed,
                        "нижний ряд без backspace и эмодзи, страница " + page
                                + (numberRow ? ", с цифрами" : ""));

                List<KeyboardLayout.Key> content =
                        pageRows.get(pageRows.size() - 2);
                int bsCount = 0;
                for (KeyboardLayout.Key k : content) {
                    if (k.action == KeyboardLayout.A_BACKSPACE) bsCount++;
                }
                KeyboardLayout.Key last = content.get(content.size() - 1);
                boolean bsWidth = last.fixed == 0f && last.weight >= 1f;
                ok(bsCount == 1 && last.action == KeyboardLayout.A_BACKSPACE
                                && bsWidth,
                        "backspace: конец последнего ряда, страница " + page
                                + (numberRow ? ", с цифрами" : ""));
            }
            ok(sameHeight, "все страницы одной высоты"
                    + (numberRow ? " с цифровым рядом" : ""));
        }

        // Нижний буквенный ряд — ровная сетка: Shift и Backspace занимают
        // столько же места, сколько буква, и не сжимают zxcvbnm / ζχψω / зхцв.
        // Shift и Backspace в буквенном ряду занимают ровно одно место, как
        // буквы, а не 48 dp: иначе нижние zxcvbnm / зхцвнм / ζχψωβνμς сжимались.
        String[] bottomGridLangs = {"ru", "ru_student", "en", "en_ycuken", "el"};
        int[] bottomGridSlots = {11, 11, 9, 12, 10};
        for (int gi = 0; gi < bottomGridLangs.length; gi++) {
            String id = bottomGridLangs[gi];
            List<List<KeyboardLayout.Key>> lr = KeyboardLayout.rows(
                    id, KeyboardLayout.PAGE_LETTERS, false, false, "→");
            List<KeyboardLayout.Key> lastLetters = lr.get(lr.size() - 2);
            boolean equal = lastLetters.size() == bottomGridSlots[gi];
            for (KeyboardLayout.Key k : lastLetters) {
                if (k.fixed != 0f || k.weight != 1f) equal = false;
            }
            ok(equal, "нижний буквенный ряд — ровная сетка: " + id);
        }

        // Язык распознавания речи следует текущей раскладке.
        ok("ru_RU".equals(KeyboardLayout.locale("ru"))
                && "ru_RU".equals(KeyboardLayout.locale("ru_student")),
                "голос: русские раскладки -> ru_RU");
        ok("en_US".equals(KeyboardLayout.locale("en"))
                && "en_US".equals(KeyboardLayout.locale("en_ycuken")),
                "голос: английские раскладки -> en_US");
        ok("el_GR".equals(KeyboardLayout.locale("el")),
                "голос: греческая раскладка -> el_GR");

        // VoiceBus доставляет текст и хранит его, если IME ещё не подключён.
        final String[] spoken = new String[1];
        VoiceBus.Listener voice = new VoiceBus.Listener() {
            @Override public void onVoiceText(String text) {
                spoken[0] = text;
            }
        };
        VoiceBus.setListener(voice);
        VoiceBus.deliver("привет");
        ok("привет".equals(spoken[0]), "голос: текст доставлен в IME");
        VoiceBus.clearListener(voice);
        VoiceBus.deliver("пока");
        ok(!"пока".equals(spoken[0]),
                "голос: без слушателя текст не теряется сразу");
        VoiceBus.setListener(voice);
        ok("пока".equals(spoken[0]),
                "голос: отложенный текст доставлен после подключения");
        VoiceBus.clearListener(voice);

        // Голосовая расшифровка: команды, регистр, пробелы.
        ok("стоп!".equals(VoiceText.tidy("стоп  восклицательный знак")),
                "голос: «восклицательный знак» -> «!»");
        ok("почему?".equals(VoiceText.tidy("почему вопросительный знак")),
                "голос: «вопросительный знак» -> «?»");
        ok("да. Нет".equals(VoiceText.tidy("да.  нет")),
                "голос: заглавная после точки");
        ok("строка\nВторая".equals(
                        VoiceText.tidy("строка новая строка вторая")),
                "голос: «новая строка» -> перевод строки");
        ok("привет".equals(VoiceText.tidy("  привет  ")),
                "голос: лишние пробелы убраны, середина фразы — строчная");
        ok("привет; пока".equals(
                        VoiceText.tidy("привет поставь точку с запятой пока")),
                "голос: «поставь точку с запятой» -> «;»");
        ok("да: нет".equals(VoiceText.tidy("да поставь двоеточие нет")),
                "голос: «поставь двоеточие» -> «:»");
        ok("он сказал: «да»".equals(VoiceText.tidy(
                        "он сказал поставь двоеточие открыть кавычки да закрыть кавычки")),
                "голос: кавычки и двоеточие");
        ok("один \u2014 два".equals(VoiceText.tidy("один тире два")),
                "голос: «тире» -> «—»");
        ok("стоп\u2026".equals(VoiceText.tidy("стоп многоточие")),
                "голос: многоточие");
        ok("привет\n\nМир".equals(
                        VoiceText.tidy("привет новый абзац мир")),
                "голос: «новый абзац» сохраняет пустую строку");
        ok("Привет".equals(VoiceText.tidy("с большой буквы привет")),
                "голос: «с большой буквы» поднимает следующую букву");
        ok("привет точка".equals(VoiceText.tidy("привет точка")),
                "голос: обычное слово «точка» не превращается в знак");
        ok(VoiceText.isDeleteWordCommand("Удали последнее слово."),
                "голос: команда удаления последнего слова");
        ok(VoiceText.isDeleteWordCommand("сотри слово!"),
                "голос: короткая команда удаления слова");
        ok(!VoiceText.isDeleteWordCommand("удали слово из текста"),
                "голос: обычная фраза не считается командой");

        List<String> ids = KeyboardLayout.letterIds();
        ok(ids.size() >= 40, "раскладок в каталоге: " + ids.size());
        int broken = 0;
        for (String id : ids) {
            List<List<KeyboardLayout.Key>> rows = KeyboardLayout.rows(
                    id, KeyboardLayout.PAGE_LETTERS, false, false, "→");
            if (rows.isEmpty()
                    || !hasAction(rows, KeyboardLayout.A_SPACE)
                    || !hasAction(rows, KeyboardLayout.A_ENTER)
                    || !hasAction(rows, KeyboardLayout.A_BACKSPACE)) {
                broken++;
                System.out.println("     нет управления: " + id);
            }
            for (KeyboardLayout.Key k : flat(rows)) {
                if (k.action == KeyboardLayout.A_CHAR && k.label.isEmpty()) {
                    broken++;
                    System.out.println("     пустая клавиша: " + id);
                }
            }
        }
        ok(broken == 0, "все раскладки собираются");

        int heightMismatch = 0;
        for (String id : ids) {
            if (id.startsWith("custom:")) continue;
            for (boolean numberRow : new boolean[]{false, true}) {
                int lettersHeight = KeyboardLayout.rows(
                        id, KeyboardLayout.PAGE_LETTERS, false, numberRow, "→").size();
                int symbolsHeight = KeyboardLayout.rows(
                        id, KeyboardLayout.PAGE_SYMBOLS, false, numberRow, "→").size();
                int symbols2Height = KeyboardLayout.rows(
                        id, KeyboardLayout.PAGE_SYMBOLS2, false, numberRow, "→").size();
                int emojiHeight = KeyboardLayout.rows(
                        id, KeyboardLayout.PAGE_EMOJI, false, numberRow, "→").size();
                if (lettersHeight != symbolsHeight || lettersHeight != emojiHeight
                        || lettersHeight != symbols2Height) {
                    heightMismatch++;
                    System.out.println("     высота: " + id
                            + (numberRow ? " + цифры" : "")
                            + " " + lettersHeight + "/" + symbolsHeight
                            + "/" + symbols2Height + "/" + emojiHeight);
                }
            }
        }
        ok(heightMismatch == 0,
                "высота букв, символов и эмодзи совпадает во всех раскладках");

        int duplicates = 0;
        for (String id : ids) {
            if (id.startsWith("custom:")) continue;
            Set<Character> seen = new HashSet<>();
            for (KeyboardLayout.Key k : flat(KeyboardLayout.rows(
                    id, KeyboardLayout.PAGE_LETTERS, false, false, "→"))) {
                if (k.action != KeyboardLayout.A_CHAR || k.label.length() != 1) continue;
                char c = k.label.charAt(0);
                if (!Character.isLetter(c)) continue;
                if (!seen.add(c)) {
                    duplicates++;
                    System.out.println("     повтор: " + id + " " + c);
                }
            }
        }
        ok(duplicates == 0, "в раскладках нет повторяющихся букв");

        List<List<KeyboardLayout.Key>> ipa = KeyboardLayout.rows(
                "ipa", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        String ipaText = KeyboardLayout.lettersOf(ipa);
        ok(ipaText.contains("ə") && ipaText.contains("ʃ"), "МФА: буквы и знаки");

        List<List<KeyboardLayout.Key>> el = KeyboardLayout.rows(
                "el", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        String elText = KeyboardLayout.lettersOf(el);
        ok(elText.contains("ς"), "греческая раскладка: есть ς");
        boolean elAccent = false;
        for (KeyboardLayout.Key k : flat(el)) {
            if ("α".equals(k.label) && "ά".equals(k.longOutput)) elAccent = true;
        }
        ok(elAccent, "греческая раскладка: долгое нажатие даёт ударение");
        ok(KeyboardLayout.hasDictionary("el"), "греческий словарь подключён");

        List<KeyboardLayout.Key> customRow = new ArrayList<>();
        customRow.add(new KeyboardLayout.Key(KeyboardLayout.A_CHAR, "ж", "ж", 1f,
                null, null, KeyboardLayout.ICON_NONE));
        List<List<KeyboardLayout.Key>> customRows = new ArrayList<>();
        customRows.add(customRow);
        KeyboardLayout.putCustom(new KeyboardLayout.Custom("test", "Тест", true, customRows));
        List<List<KeyboardLayout.Key>> custom = KeyboardLayout.rows(
                "custom:test", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        ok(hasAction(custom, KeyboardLayout.A_SPACE)
                && hasAction(custom, KeyboardLayout.A_ENTER)
                && hasAction(custom, KeyboardLayout.A_BACKSPACE),
                "своя раскладка получает управление");
        boolean customCaps = false;
        for (KeyboardLayout.Key k : flat(KeyboardLayout.rows(
                "custom:test", KeyboardLayout.PAGE_LETTERS, true, false, "→"))) {
            if ("Ж".equals(k.label)) customCaps = true;
        }
        ok(customCaps, "своя раскладка переводится в верхний регистр");
        int customHeight = custom.size();
        boolean customSameHeight = true;
        for (int page : new int[]{KeyboardLayout.PAGE_SYMBOLS,
                KeyboardLayout.PAGE_SYMBOLS2, KeyboardLayout.PAGE_EMOJI}) {
            if (KeyboardLayout.rows("custom:test", page, false, false, "→").size()
                    != customHeight) {
                customSameHeight = false;
            }
        }
        ok(customSameHeight, "своя раскладка: страницы одной высоты");
        KeyboardLayout.removeCustom("test");

        // Полностью буквальная раскладка из редактора: без автодобавок.
        List<KeyboardLayout.Key> onlyPhoto = new ArrayList<>();
        onlyPhoto.add(new KeyboardLayout.Key(KeyboardLayout.A_CHAR, "ф", "ф", 2f,
                "Ф", "Ф", KeyboardLayout.ICON_NONE, 33f, 0xFF112233, 0xFFFFFFFF, 120));
        List<List<KeyboardLayout.Key>> literalRows = new ArrayList<>();
        literalRows.add(onlyPhoto);
        List<KeyboardLayout.Key> symPage = new ArrayList<>();
        symPage.add(new KeyboardLayout.Key(KeyboardLayout.A_CHAR, "€", "€", 1f,
                null, null, KeyboardLayout.ICON_NONE));
        List<List<KeyboardLayout.Key>> literalSym = new ArrayList<>();
        literalSym.add(symPage);
        Map<Integer, List<List<KeyboardLayout.Key>>> customPages = new LinkedHashMap<>();
        customPages.put(KeyboardLayout.PAGE_SYMBOLS, literalSym);
        KeyboardLayout.putCustom(new KeyboardLayout.Custom(
                "literal", "Буквально", true, literalRows, customPages, false));
        List<List<KeyboardLayout.Key>> literal = KeyboardLayout.rows(
                "custom:literal", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        ok(literal.size() == 1 && literal.get(0).size() == 1,
                "буквальная раскладка не дописывает ряды и клавиши");
        KeyboardLayout.Key literalKey = literal.get(0).get(0);
        ok(literalKey.fixed == 33f && literalKey.fillColor == 0xFF112233
                        && literalKey.textSize == 120,
                "своя клавиша: ширина, цвет и размер сохраняются");
        List<List<KeyboardLayout.Key>> literalSymbols = KeyboardLayout.rows(
                "custom:literal", KeyboardLayout.PAGE_SYMBOLS, false, false, "→");
        ok(literalSymbols.size() == 1
                        && "€".equals(literalSymbols.get(0).get(0).label),
                "своя страница символов используется без автодобавок");
        List<List<KeyboardLayout.Key>> generated = KeyboardLayout.defaultPage(
                KeyboardLayout.PAGE_SYMBOLS2, 5, "ТЕ", "→", null);
        ok(generated.size() == 5 && hasAction(generated, KeyboardLayout.A_ENTER),
                "defaultPage строит страницу нужной высоты");
        KeyboardLayout.removeCustom("literal");

        // Копия встроенной раскладки сохраняет словарь и локаль.
        List<List<KeyboardLayout.Key>> copyRows = KeyboardLayout.rows(
                "ru", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        KeyboardLayout.putCustom(new KeyboardLayout.Custom(
                "dictcopy", "Копия", true, copyRows, null, false, "ru"));
        ok(KeyboardLayout.hasDictionary("custom:dictcopy"),
                "копия русской раскладки получает словарь");
        ok("ru".equals(KeyboardLayout.dictionaryLang("custom:dictcopy")),
                "словарь копии — русский");
        ok("ru_RU".equals(KeyboardLayout.locale("custom:dictcopy")),
                "локаль копии — из русского словаря");
        ok(KeyboardLayout.shift("custom:dictcopy"),
                "копия сохраняет заглавные буквы");
        KeyboardLayout.putCustom(new KeyboardLayout.Custom(
                "nodict", "Без словаря", true, copyRows, null, false, null));
        ok(!KeyboardLayout.hasDictionary("custom:nodict"),
                "раскладка без словаря не делает подсказок");
        KeyboardLayout.removeCustom("dictcopy");
        KeyboardLayout.removeCustom("nodict");

        List<List<KeyboardLayout.Key>> sym = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_SYMBOLS, false, false, "→");
        ok(sym.size() == 4, "символы: 4 ряда, как в HeliBoard");
        boolean ruble = false, emojiKey = false, at = false, slash = false;
        boolean digitPercent = false, symSlots = true;
        for (int r = 0; r < sym.size() - 1; r++) {
            if (sym.get(r).size() < 9 || sym.get(r).size() > 10) symSlots = false;
            float slots = 0;
            for (KeyboardLayout.Key k : sym.get(r)) slots += k.weight;
            if (Math.abs(slots - 10f) > 0.001f) symSlots = false;
        }
        for (int r = 0; r < sym.size(); r++) {
            for (KeyboardLayout.Key k : sym.get(r)) {
                if ("₽".equals(k.label)) ruble = true;
                if ("@".equals(k.label)) at = true;
                if ("/".equals(k.label)) slash = true;
                if (k.action == KeyboardLayout.A_EMOJI) emojiKey = true;
                if (r == 0 && "1".equals(k.label) && "%".equals(k.longOutput)) {
                    digitPercent = true;
                }
            }
        }
        ok(ruble && at && slash, "символы HeliBoard: рубль, @ и /");
        ok(digitPercent, "символы HeliBoard: % на долгом нажатии 1");
        ok(!emojiKey, "символы: кнопка эмодзи только в верхней полосе");
        ok(symSlots, "символы: каждый ряд содержимого — ровно 10 мест");
        boolean moreSymbols = false;
        for (KeyboardLayout.Key k : flat(sym)) {
            if (k.action == KeyboardLayout.A_SYMBOLS2) moreSymbols = true;
        }
        ok(moreSymbols, "символы: #+= открывает вторую страницу");

        List<List<KeyboardLayout.Key>> sym2 = KeyboardLayout.rows(
                "ru", KeyboardLayout.PAGE_SYMBOLS2, false, false, "→");
        boolean currency = false, math = false, brackets = false, backToSym = false;
        for (KeyboardLayout.Key k : flat(sym2)) {
            if ("\u20AC".equals(k.label)) currency = true;
            if ("\u2260".equals(k.label)) math = true;
            if ("[".equals(k.label)) brackets = true;
            if (k.action == KeyboardLayout.A_SYMBOLS1) backToSym = true;
        }
        ok(currency && math && brackets && backToSym,
                "вторая страница символов: валюты, математика, скобки");

        // --- полный набор символов HeliBoard/Gboard
        ok(sym.size() == 4, "символы 123: 3 ряда содержимого + нижний");
        ok(labels(sym.get(0)).equals("1|2|3|4|5|6|7|8|9|0|"),
                "символы 123: первый ряд — цифры");
        ok(labels(sym.get(1)).equals("@|#|₽|_|&|-|+|(|)|/|"),
                "символы 123: ряд @ # ₽ _ & - + ( ) /");
        ok(labels(sym.get(2)).equals("#+=|*|\"|'|:|;|!|?|←|"),
                "символы 123: последний ряд с #+= и backspace");
        KeyboardLayout.Key symQuote = key(sym, "\"");
        ok(symQuote != null && symQuote.alts.length == 5
                        && "„".equals(symQuote.alts[0])
                        && "»".equals(symQuote.alts[4]),
                "символы 123: у кавычки все типографские варианты");
        KeyboardLayout.Key symCurrency = key(sym, "₽");
        ok(symCurrency != null && contains(symCurrency.alts, "€")
                        && contains(symCurrency.alts, "£")
                        && contains(symCurrency.alts, "¥")
                        && contains(symCurrency.alts, "$"),
                "символы 123: у рубля валюты в долгом нажатии");
        ok(bottomHas(sym, KeyboardLayout.A_EMOJI) == false
                        && !hasAction(sym, KeyboardLayout.A_EMOJI),
                "символы 123: эмодзи не в нижнем ряду и не на странице");

        ok(sym2.size() == 4, "#+=: 3 ряда содержимого + нижний");
        ok(labels(sym2.get(0)).equals("~|`|||•|√|π|÷|×|¶|∆|"),
                "#+=: первый ряд — ~ ` | • и математика");
        ok(labels(sym2.get(1)).equals("$|€|£|¥|^|°|=|≠|{|}|"),
                "#+=: второй ряд — валюты, степень и скобки");
        ok(labels(sym2.get(2)).equals("123|©|®|™|%|[|]|<|>|←|"),
                "#+=: последний ряд — 123, типографика и backspace");
        KeyboardLayout.Key symBullet = key(sym2, "•");
        ok(symBullet != null && contains(symBullet.alts, "♥")
                        && contains(symBullet.alts, "♪")
                        && contains(symBullet.alts, "♣"),
                "#+=: у точки все значки HeliBoard");
        KeyboardLayout.Key symCaret = key(sym2, "^");
        ok(symCaret != null && contains(symCaret.alts, "↑")
                        && contains(symCaret.alts, "←")
                        && contains(symCaret.alts, "→"),
                "#+=: у ^ стрелки");
        KeyboardLayout.Key symDegree = key(sym2, "°");
        ok(symDegree != null && contains(symDegree.alts, "′")
                        && contains(symDegree.alts, "″"),
                "#+=: у градуса минуты и секунды");
        KeyboardLayout.Key symPipe = key(sym2, "|");
        ok(symPipe != null && contains(symPipe.alts, "\\"),
                "#+=: у | есть обратный слэш");
        KeyboardLayout.Key symPercent = key(sym2, "%");
        ok(symPercent != null && contains(symPercent.alts, "℅")
                        && contains(symPercent.alts, "‰"),
                "#+=: у % есть ℅ и ‰");
        KeyboardLayout.Key symEquals = key(sym2, "=");
        ok(symEquals != null && contains(symEquals.alts, "⁼")
                        && contains(symEquals.alts, "≈")
                        && contains(symEquals.alts, "∞"),
                "#+=: у = есть ⁼ ≈ ∞");
        ok(!bottomHas(sym2, KeyboardLayout.A_EMOJI)
                        && !bottomHas(sym, KeyboardLayout.A_EMOJI)
                        && !hasAction(sym, KeyboardLayout.A_EMOJI)
                        && !hasAction(sym2, KeyboardLayout.A_EMOJI),
                "эмодзи не в нижнем ряду и не на страницах символов");
        ok(bottomHas(sym, KeyboardLayout.A_BACKSPACE) == false
                        && bottomHas(sym2, KeyboardLayout.A_BACKSPACE) == false,
                "backspace не в нижнем ряду на обеих страницах символов");

        // С включённым числовым рядом появляется настоящий ряд цифр,
        // а верхний ряд знаков HeliBoard становится видимым.
        List<List<KeyboardLayout.Key>> symNum = KeyboardLayout.rows(
                "ru", KeyboardLayout.PAGE_SYMBOLS, false, true, "→");
        ok(symNum.size() == 5, "символы + числовой ряд: 5 рядов");
        ok(labels(symNum.get(0)).equals("1|2|3|4|5|6|7|8|9|0|"),
                "символы + числовой ряд: цифры вверху");
        KeyboardLayout.Key numOne = key(symNum, "1");
        ok(numOne != null && contains(numOne.alts, "¹")
                        && contains(numOne.alts, "½"),
                "символы + числовой ряд: у 1 степени и дроби");
        ok(labels(symNum.get(1)).equals("%|\\|||=|[|]|<|>|{|}|"),
                "символы + числовой ряд: видимый ряд % \\ | = [ ] < > { }");
        ok(labels(symNum.get(4)).equals("АБВ|РУ|,|пробел|.|→|"),
                "символы + числовой ряд: нижний ряд не сдвинулся");

        List<List<KeyboardLayout.Key>> sym2Num = KeyboardLayout.rows(
                "ru", KeyboardLayout.PAGE_SYMBOLS2, false, true, "→");
        ok(sym2Num.size() == 5, "#+= + числовой ряд: 5 рядов");
        ok(labels(sym2Num.get(2)).equals("©|®|™|%|\\|[|]|<|>|&|"),
                "#+= + числовой ряд: типографика, амперсанд и слэш");
        ok(labels(sym2Num.get(3)).equals("123|↑|↓|←|→|‹|›|≤|≥|←|"),
                "#+= + числовой ряд: 123, стрелки и backspace");
        ok(!hasAction(sym2Num, KeyboardLayout.A_EMOJI)
                        && !bottomHas(sym2Num, KeyboardLayout.A_EMOJI),
                "#+= + числовой ряд: эмодзи не на странице");

        List<List<KeyboardLayout.Key>> em = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_EMOJI, false, false, "→");
        int emojiCount = 0;
        boolean emojiSlots = true;
        for (int i = 0; i < em.size() - 1; i++) {
            if (em.get(i).size() != 10) emojiSlots = false;
            for (KeyboardLayout.Key k : em.get(i)) {
                if (k.action == KeyboardLayout.A_CHAR && !k.label.isEmpty()) emojiCount++;
            }
        }
        ok(em.size() == 4 && emojiCount == 29 && emojiSlots,
                "эмодзи: 29 штук по 10 мест, столько же рядов, сколько у букв");

        // Полный набор Unicode 18.0 для панели эмодзи.
        ok(EmojiData.GROUPS.length == 9 && EmojiData.NAMES.length == 9,
                "эмодзи: девять категорий Unicode");
        ok(EmojiData.total() > 3900,
                "эмодзи: полный набор Unicode 18.0, а не маленький список");
        List<String> allEmoji = EmojiData.all();
        ok(allEmoji.size() == EmojiData.total()
                        && allEmoji.contains("\uD83E\uDEEB")
                        && allEmoji.contains("\uD83E\uDEF9")
                        && allEmoji.contains("\uD83C\uDDF7\uD83C\uDDFA"),
                "эмодзи: новые Emoji 18.0 и флаги на месте");
        ok(Files.isRegularFile(Paths.get("assets/tinyasr/en-ru-uk.tzf.gz"))
                        && Files.size(Paths.get(
                                "assets/tinyasr/en-ru-uk.tzf.gz")) > 30_000_000
                        && Files.isRegularFile(Paths.get(
                                "assets/tinyasr/tinylid.bin.gz"))
                        && Files.isRegularFile(Paths.get(
                                "assets/tinyasr/silero_vad.onnx.gz"))
                        && Files.isRegularFile(Paths.get(
                                "libs/tinyasr/jni/arm64-v8a/libtinyasr_jni.so")),
                "голос: модель tinyasr en-ru-uk, tinylid, VAD и JNI лежат в APK");
        ok("18.0".equals(EmojiData.UNICODE_VERSION)
                        && Files.size(Paths.get("assets/emoji/NotoColorEmoji.ttf"))
                        > 1_000_000,
                "эмодзи: шрифт Noto Color Emoji для новых глифов на месте");

        // Названия нейтральные: ЙЦУКЕН — не главная раскладка.
        ok("Русский".equals(KeyboardLayout.name("ru")),
                "русская раскладка называется просто «Русский»");
        ok(KeyboardLayout.name("en_ycuken").contains("12/11/10"),
                "широкая английская раскладка видна по геометрии");
        ok(KeyboardLayout.letterIds().contains("en_ycuken"),
                "en_ycuken есть в каталоге доступных раскладок");

        // --- словарь
        List<String> lines = new ArrayList<>();
        lines.addAll(Files.readAllLines(Paths.get("assets/ru_words.txt"),
                StandardCharsets.UTF_8));
        lines.addAll(Files.readAllLines(Paths.get("assets/ru_extra.txt"),
                StandardCharsets.UTF_8));
        lines.addAll(Files.readAllLines(Paths.get("assets/en_words.txt"),
                StandardCharsets.UTF_8));
        lines.addAll(Files.readAllLines(Paths.get("assets/el_words.txt"),
                StandardCharsets.UTF_8));
        WordList wl = new WordList();
        wl.load(lines);
        ok(wl.size() >= 250000, "словарь: " + wl.size() + " слов");
        ok(wl.isKnown("привет") && wl.isKnown("молоко") && wl.isKnown("hello"),
                "частые слова на месте");
        ok(!wl.isKnown("малоко"), "опечатки в словаре нет");
        ok(wl.isKnown("είναι") && wl.isKnown("ειναι"),
                "греческое слово находится без ударений");

        // Полный список словоформ: защита настоящих слов от автозамены.
        DictBloom bloomRu = new DictBloom(
                Files.readAllBytes(Paths.get("assets/known_ru.bin")));
        DictBloom bloomEn = new DictBloom(
                Files.readAllBytes(Paths.get("assets/known_en.bin")));
        ok(bloomRu.contains("абажурчик") && bloomRu.contains("аалферова"),
                "фильтр: редкие формы и фамилии на месте");
        ok(!bloomRu.contains("абажурчикх") && !bloomRu.contains("малоко"),
                "фильтр: опечаток нет");
        ok(bloomEn.contains("farmed") && bloomEn.contains("sarah")
                        && !bloomEn.contains("helo"),
                "фильтр: английские формы и имена на месте");

        List<String> g1 = wl.suggest("ειν", 3, new HashMap<String,Integer>());
        ok(!g1.isEmpty() && WordUtil.fold(g1.get(0)).startsWith("ειν"),
                "греческая подсказка: " + (g1.isEmpty() ? "нет" : g1.get(0)));

        Map<String,Integer> none = new HashMap<>();
        List<String> sw1 = wl.swipe("привет", 3, none);
        ok(!sw1.isEmpty() && "привет".equals(sw1.get(0)),
                "свайп: привет");
        List<String> sw2 = wl.swipe("прпрыивет", 3, none);
        ok(sw2.contains("привет"),
                "свайп: лишние клавиши на пути не мешают");
        List<String> sw3 = wl.swipe("hello", 3, none);
        ok(!sw3.isEmpty() && "hello".equals(sw3.get(0)),
                "свайп: hello");
        List<String> sw4 = wl.swipe("прпррыиивет", 3, none);
        ok(!sw4.isEmpty() && "привет".equals(sw4.get(0)),
                "свайп: длинный шумный путь всё ещё даёт привет");
        List<String> sw5 = wl.swipe("рпрыивет", 3, none);
        ok(!sw5.contains("привет"),
                "свайп: путь с чужой первой буквы не даёт привет");
        ok(wl.isKnown("свайп") && wl.isKnown("имба"),
                "современные слова есть в словаре");
        List<String> sw6 = wl.swipe("сдфцвцфдсасшертыйкиоп", 3, none);
        ok(!sw6.isEmpty() && "свайп".equals(sw6.get(0)),
                "свайп: шумный путь распознаёт свайп");
        List<String> sw7 = wl.swipe("икьмнбвцфдса", 3, none);
        ok(!sw7.isEmpty() && "имба".equals(sw7.get(0)),
                "свайп: шумный путь распознаёт имба");
        List<String> sw8 = wl.swipe("ко", 5, none);
        boolean tooLong = false;
        for (String w : sw8) if (w.length() > 5) tooLong = true;
        ok(!sw8.isEmpty() && !tooLong && !sw8.contains("компьютер"),
                "свайп: слово длиннее пути не выдумывается");

        // Геометрия на «ЯШЕРТЫ»: раньше «дела» превращалось в «детка»,
        // потому что путь д→е→л→а проходит и через т, и через к.
        Map<Character, float[]> sc = studentCenters();
        List<String> gd = studentSwipe(wl, sc, none, "дела");
        ok(!gd.isEmpty() && "дела".equals(gd.get(0)),
                "свайп ЯШЕРТЫ: дела, а не детка (" + gd + ")");
        List<String> gk = studentSwipe(wl, sc, none, "детка");
        ok(!gk.isEmpty() && "детка".equals(gk.get(0)),
                "свайп ЯШЕРТЫ: детка (" + gk + ")");
        List<String> gm = studentSwipe(wl, sc, none, "мой");
        ok(!gm.isEmpty() && "мой".equals(gm.get(0)),
                "свайп ЯШЕРТЫ: мой (" + gm + ")");
        List<String> gs = studentSwipe(wl, sc, none, "сладкий");
        ok(!gs.isEmpty() && "сладкий".equals(gs.get(0)),
                "свайп ЯШЕРТЫ: сладкий (" + gs + ")");
        List<String> gt = studentSwipe(wl, sc, none, "тебя");
        ok(!gt.isEmpty() && "тебя".equals(gt.get(0)),
                "свайп ЯШЕРТЫ: тебя (" + gt + ")");
        List<String> gp = studentSwipe(wl, sc, none, "привет");
        ok(!gp.isEmpty() && "привет".equals(gp.get(0)),
                "свайп ЯШЕРТЫ: привет (" + gp + ")");
        // Палец лёг на соседнюю «н»: путь начинается с н, но слово всё
        // равно «мой», а не «ной».
        List<String> gmf = studentSwipe(wl, sc, none, "нмой");
        ok(!gmf.isEmpty() && "мой".equals(gmf.get(0)),
                "свайп ЯШЕРТЫ: старт на соседней н всё равно мой (" + gmf + ")");
        List<String> gsp = studentSwipe(wl, sc, none, "спасибо");
        ok(!gsp.isEmpty() && "спасибо".equals(gsp.get(0)),
                "свайп ЯШЕРТЫ: спасибо (" + gsp + ")");
        List<String> gpz = studentSwipe(wl, sc, none, "пожалуйста");
        ok(!gpz.isEmpty() && "пожалуйста".equals(gpz.get(0)),
                "свайп ЯШЕРТЫ: пожалуйста (" + gpz + ")");

        // --- буфер обмена: большая история не должна раздуваться
        ok("a b c".equals(ClipboardStore.preview("a\n\n b\t c", 10)),
                "буфер: превью без переводов строк");
        ok(ClipboardStore.preview("abcdef", 3).equals("abc\u2026"),
                "буфер: длинное превью обрезается");
        ok(ClipboardStore.preview("abcdef", 6).equals("abcdef"),
                "буфер: точный размер без лишнего многоточия");
        ok(ClipboardStore.preview("1234567890123\uD83D\uDE00", 14)
                        .equals("1234567890123\u2026"),
                "буфер: эмодзи не разрезается пополам");
        String huge = new String(new char[25000]).replace('\0', 'x');
        ok(ClipboardStore.clip("  " + huge + "  ").length()
                        == ClipboardStore.MAX_TEXT,
                "буфер: один фрагмент ограничен " + ClipboardStore.MAX_TEXT);
        List<ClipboardStore.Clip> many = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            many.add(new ClipboardStore.Clip("txt" + i, i, i % 3 == 0));
        }
        List<ClipboardStore.Clip> fitted = ClipboardStore.fit(many);
        ok(fitted.size() == ClipboardStore.MAX_ITEMS,
                "буфер: история не больше " + ClipboardStore.MAX_ITEMS);
        ok(fitted.get(0).pinned && "txt99".equals(fitted.get(0).text),
                "буфер: закреплённые сверху и новее первыми");
        List<ClipboardStore.Clip> fatties = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            fatties.add(new ClipboardStore.Clip(huge.substring(0, 20000), i, false));
        }
        List<ClipboardStore.Clip> small = ClipboardStore.fit(fatties);
        int totalChars = 0;
        for (ClipboardStore.Clip c : small) totalChars += c.text.length();
        ok(totalChars <= ClipboardStore.MAX_CHARS,
                "буфер: общий объём истории ограничен "
                        + ClipboardStore.MAX_CHARS + " символами");
        ok(ClipboardStore.clip("   \n\t  ").isEmpty(),
                "буфер: пустой фрагмент не сохраняется");

        // Скриншоты не вытесняются даже при жёстких лимитах.
        List<ClipboardStore.Clip> mixed = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            mixed.add(new ClipboardStore.Clip("", i, true, true,
                    "shot-" + i + ".jpg", "image/jpeg",
                    "content://media/" + i));
        }
        for (int i = 0; i < 10; i++) {
            mixed.add(new ClipboardStore.Clip("txt" + i, i, false));
        }
        List<ClipboardStore.Clip> kept = ClipboardStore.fit(
                mixed, new ClipboardStore.Limits(3, 0, 0));
        int shots = 0, texts = 0;
        for (ClipboardStore.Clip c : kept) {
            if (c.shot) shots++;
            else texts++;
        }
        ok(shots == 5 && texts == 3,
                "буфер: скриншоты хранятся всегда, лимит — только для текста");

        long now = System.currentTimeMillis();
        List<ClipboardStore.Clip> aged = new ArrayList<>();
        aged.add(new ClipboardStore.Clip("старое", now - 10L * 86_400_000L,
                false));
        aged.add(new ClipboardStore.Clip("закреплено",
                now - 10L * 86_400_000L, true));
        aged.add(new ClipboardStore.Clip("", now - 10L * 86_400_000L, true,
                true, "shot-old.jpg", "image/jpeg", "content://old"));
        aged.add(new ClipboardStore.Clip("свежее", now, false));
        List<ClipboardStore.Clip> alive = ClipboardStore.fit(aged,
                new ClipboardStore.Limits(60, 200_000, 86_400_000L));
        boolean keptShot = false;
        for (ClipboardStore.Clip c : alive) if (c.shot) keptShot = true;
        ok(alive.size() == 3 && keptShot && !alive.contains(aged.get(0)),
                "буфер: срок убирает старое, закреплённое и скриншот остаются");

        List<ClipboardStore.Clip> endless = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            endless.add(new ClipboardStore.Clip("строка " + i, i, false));
        }
        ok(ClipboardStore.fit(endless,
                        new ClipboardStore.Limits(0, 0, 0)).size() == endless.size(),
                "буфер: без ограничений история не режется");

        // --- страны: короткие, устаревшие и с опечатками
        List<String> cen = Files.readAllLines(Paths.get("assets/countries_en.txt"),
                StandardCharsets.UTF_8);
        List<String> cru = Files.readAllLines(Paths.get("assets/countries_ru.txt"),
                StandardCharsets.UTF_8);
        CountryNames countriesEn = CountryNames.parse(cen);
        CountryNames countriesRu = CountryNames.parse(cru);
        ok(cen.size() == 200 && cru.size() == 200,
                "таблицы стран: 197 стран и три строки заголовка");

        CountryNames.Fix cf = countriesEn.fix("I love Turkey", "Turkey", false);
        ok(cf != null && "Turkey".equals(cf.oldText)
                        && "Türkiye".equals(cf.newText),
                "страна: Turkey -> Türkiye");
        cf = countriesEn.fix("turkey", "turkey", false);
        ok(cf != null && !cf.changed(),
                "страна: turkey строчная — птица, не трогаем");
        cf = countriesEn.fix("Nauru", "Nauru", false);
        ok(cf != null && "Naoero".equals(cf.newText),
                "страна: Nauru -> Naoero");
        cf = countriesEn.fix("Nauru", "Nauru", true);
        ok(cf != null && "Naoero".equals(cf.newText),
                "страна: точное старое имя важнее словаря");
        cf = countriesEn.fix("Bosnia", "Bosnia", false);
        ok(cf != null && "Bosnia and Herzegovina".equals(cf.newText),
                "страна: Bosnia -> Bosnia and Herzegovina");
        cf = countriesEn.fix("Bosnia and Herzegovina", "Herzegovina", false);
        ok(cf != null && !cf.changed(),
                "страна: полное имя уже правильное");
        cf = countriesEn.fix("Ivory Coast", "Coast", false);
        ok(cf != null && "Ivory Coast".equals(cf.oldText)
                        && "Côte d'Ivoire".equals(cf.newText),
                "страна: Ivory Coast -> Côte d'Ivoire");
        cf = countriesEn.fix("the Ivory Coast", "Coast", false);
        ok(cf != null && "the Ivory Coast".equals(cf.oldText)
                        && "Côte d'Ivoire".equals(cf.newText),
                "страна: the Ivory Coast -> Côte d'Ivoire");
        cf = countriesEn.fix("Cote d'Ivoire", "d'Ivoire", false);
        ok(cf != null && "Côte d'Ivoire".equals(cf.newText),
                "страна: Cote без диакритики -> Côte d'Ivoire");
        cf = countriesEn.fix("Germny", "Germny", false);
        ok(cf != null && "Germany".equals(cf.newText),
                "страна: Germny -> Germany");
        ok(countriesEn.fix("Germny", "Germny", true) == null,
                "страна: известное слово не переделываем");
        cf = countriesEn.fix("germny", "germny", false);
        ok(cf != null && "Germany".equals(cf.newText),
                "страна: строчная опечатка тоже исправляется");
        cf = countriesEn.fix("Holland", "Holland", false);
        ok(cf != null && "Netherlands".equals(cf.newText),
                "страна: Holland -> Netherlands");
        cf = countriesEn.fix("holland", "holland", false);
        ok(cf != null && !cf.changed(),
                "страна: holland строчная — ткань, не трогаем");
        cf = countriesEn.fix("Macedonia", "Macedonia", false);
        ok(cf != null && "North Macedonia".equals(cf.newText),
                "страна: Macedonia -> North Macedonia");
        cf = countriesEn.fix("North Macedonia", "Macedonia", false);
        ok(cf != null && !cf.changed(),
                "страна: North Macedonia не удваивается");
        cf = countriesEn.fix("Burma", "Burma", false);
        ok(cf != null && "Myanmar".equals(cf.newText),
                "страна: Burma -> Myanmar");
        cf = countriesEn.fix("Swaziland", "Swaziland", false);
        ok(cf != null && "Eswatini".equals(cf.newText),
                "страна: Swaziland -> Eswatini");
        cf = countriesEn.fix("Congo", "Congo", false);
        ok(cf != null && !cf.changed(), "страна: Congo не ломается");
        cf = countriesEn.fix("mali", "mali", false);
        ok(cf != null && !cf.changed(),
                "страна: mali не превращается в mail");
        cf = countriesEn.fix("ceylon", "ceylon", false);
        ok(cf != null && !cf.changed(),
                "страна: ceylon не превращается в cylon");
        cf = countriesEn.fix("Guinea Bissau", "Bissau", false);
        ok(cf != null && "Guinea-Bissau".equals(cf.newText),
                "страна: Guinea Bissau -> Guinea-Bissau");
        cf = countriesEn.fix("the Ukraine", "Ukraine", false);
        ok(cf != null && "Ukraine".equals(cf.newText),
                "страна: the Ukraine -> Ukraine");

        cf = countriesRu.fix("Науру", "Науру", false);
        ok(cf != null && "Наоэро".equals(cf.newText),
                "страна: Науру -> Наоэро");
        cf = countriesRu.fix("Турция", "Турция", false);
        ok(cf != null && !cf.changed(), "страна: Турция не меняется");
        cf = countriesRu.fix("Босния", "Босния", false);
        ok(cf != null && "Босния и Герцеговина".equals(cf.newText),
                "страна: Босния -> Босния и Герцеговина");
        cf = countriesRu.fix("Голландия", "Голландия", false);
        ok(cf != null && "Нидерланды".equals(cf.newText),
                "страна: Голландия -> Нидерланды");
        ok(countriesRu.fix("Голландии", "Голландии", false) == null,
                "страна: падеж «Голландии» не трогаем");
        ok(countriesRu.fix("Филиппин", "Филиппин", false) == null,
                "страна: падеж «Филиппин» не трогаем");
        cf = countriesRu.fix("Германи", "Германи", false);
        ok(cf != null && "Германия".equals(cf.newText),
                "страна: Германи -> Германия");
        ok(countriesRu.fix("Германии", "Германии", false) == null,
                "страна: падеж «Германии» не трогаем");
        cf = countriesRu.fix("Того", "Того", false);
        ok(cf != null && !cf.changed(), "страна: Того с заглавной");
        cf = countriesRu.fix("того", "того", false);
        ok(cf != null && !cf.changed(),
                "страна: местоимение «того» не трогаем");
        cf = countriesRu.fix("катар", "катар", false);
        ok(cf != null && !cf.changed(),
                "страна: «катар» не превращается в «катер»");
        cf = countriesRu.fix("Берег Слоновой Кости", "Кости", false);
        ok(cf != null && "Кот-д’Ивуар".equals(cf.newText),
                "страна: Берег Слоновой Кости -> Кот-д’Ивуар");
        cf = countriesRu.fix("Восточный Тимор", "Тимор", false);
        ok(cf != null && "Тимор-Лесте".equals(cf.newText),
                "страна: Восточный Тимор -> Тимор-Лесте");
        cf = countriesRu.fix("Туркмения", "Туркмения", false);
        ok(cf != null && "Туркменистан".equals(cf.newText),
                "страна: Туркмения -> Туркменистан");
        cf = countriesRu.fix("Кот д'Ивуар", "д'Ивуар", false);
        ok(cf != null && "Кот-д’Ивуар".equals(cf.newText),
                "страна: Кот д'Ивуар -> Кот-д’Ивуар");
        cf = countriesRu.fix("Папуа Новая Гвинея", "Гвинея", false);
        ok(cf != null && "Папуа-Новая Гвинея".equals(cf.newText),
                "страна: Папуа Новая Гвинея -> через дефис");

        String[] tail = CountryNames.expandedTail(
                "Bosnia", "Bosnia and Herzegovina");
        ok(tail != null && tail.length == 2
                        && "and".equals(tail[0]) && "Herzegovina".equals(tail[1]),
                "страна: хвост полного названия не теряется");
        tail = CountryNames.expandedTail(
                "Босния", "Босния и Герцеговина");
        ok(tail != null && tail.length == 2 && "и".equals(tail[0]),
                "страна: русский хвост полного названия");
        ok(CountryNames.expandedTail("Turkey", "Türkiye") == null,
                "страна: у Türkiye хвоста нет");
        ok(CountryNames.expandedTail(
                "the Ivory Coast", "Côte d'Ivoire") == null,
                "страна: у Côte d'Ivoire хвоста нет");

        List<String> s1 = wl.suggest("прив", 3, none);
        ok(!s1.isEmpty() && s1.get(0).equals("привет"), "подсказка прив -> привет");
        ok(s1.size() <= 3, "подсказок не больше лимита");
        for (String w : s1) ok(w.startsWith("прив"), "подсказка начинается с префикса: " + w);

        Map<String,Integer> user = new HashMap<>();
        user.put("приветик", 3);
        List<String> s2 = wl.suggest("прив", 3, user);
        ok(s2.get(0).equals("приветик"), "своё слово выше встроенного");

        Map<String,Integer> one = new HashMap<>();
        one.put("приветик", 1);
        List<String> s3 = wl.suggest("прив", 3, one);
        ok(!s3.contains("приветик"), "слово с одним использованием не подсказывается");

        ok("молоко".equals(wl.correct("малоко", none)), "автозамена: малоко -> молоко");
        ok("привет".equals(wl.correct("превет", none)), "автозамена: превет -> привет");
        ok("hello".equals(wl.correct("helo", none)), "автозамена: helo -> hello");
        ok("receive".equals(wl.correct("recieve", none)), "автозамена: recieve -> receive");
        ok(wl.correct("farmed", none) == null,
                "форма farmed не превращается в farmer");
        ok(wl.correct("boxed", none) == null,
                "форма boxed не превращается в boxer");
        ok(wl.correct("привет", none) == null, "правильное слово не трогаем");
        ok("добрый".equals(wl.correct("жобрый", none)),
                "автозамена: жобрый -> добрый");
        ok("добрый".equals(wl.correct("фобрый", none)),
                "автозамена: фобрый -> добрый");
        ok(wl.correct("жанна", none) == null,
                "автозамена: короткое имя «жанна» не трогаем");
        ok(wl.correct("жизнь", none) == null,
                "автозамена: известное слово с редкой буквой не трогаем");
        ok("hello".equals(wl.correct("gello", none)),
                "автозамена: gello -> hello");
        ok(wl.correct("телефон", none) == null, "частое слово не трогаем");
        ok(wl.correct("аааа", none) == null, "мусор не исправляем");

        String fix = wl.correct("малоко", none);
        ok(fix != null && fix.charAt(0) == 'м', "автозамена не меняет первую букву");

        WordList protect = new WordList();
        List<String> pl = new ArrayList<>();
        pl.add("молоко\t3688");
        protect.load(pl);
        ok("молоко".equals(protect.correct("малоко", none)),
                "без полного словаря опечатка исправляется");
        protect.setKnownWords(new WordList.KnownWords() {
            @Override public boolean contains(String word) {
                return "малоко".equals(word);
            }
        });
        ok(protect.correct("малоко", none) == null,
                "полный словарь защищает слово от замены");

        WordList rare = new WordList();
        List<String> rl = new ArrayList<>();
        rl.add("молоко\t100");
        rare.load(rl);
        ok(rare.correct("малоко", none) == null,
                "на редкое слово не заменяем");

        ok(WordUtil.keepAsTyped("Максим", false)
                        && WordUtil.keepAsTyped("ПРИВЕТ", false)
                        && !WordUtil.keepAsTyped("Максим", true)
                        && !WordUtil.keepAsTyped("привет", false),
                "имена и аббревиатуры не трогаем");

        // Следующее слово: встроенные пары и обучение с сохранением.
        try {
            java.io.File dir = Files.createTempDirectory("xiboard-next").toFile();
            NextWords next = new NextWords(dir);
            List<String> seeded = next.suggest("добрый", 3);
            ok(seeded.contains("день"), "следующее слово: «добрый» -> «день»");
            ok(next.suggest("новый", 3).isEmpty(),
                    "следующее слово: неизвестная пара пуста");

            next.learn("проект", "готов");
            next.learn("проект", "готов");
            next.learn("проект", "сдан");
            ok("готов".equals(next.suggest("проект", 1).get(0)),
                    "следующее слово: выученная пара важнее редкой");

            // Тройка слов точнее пары и переживает перезапуск.
            next.learn("я", "хочу", "спать");
            next.learn("я", "хочу", "спать");
            next.learn("я", "хочу", "есть");
            ok("спать".equals(next.suggest("я", "хочу", 1).get(0)),
                    "следующее слово: тройка важнее пары");
            List<String> ranked = next.rank("я", "хочу",
                    new ArrayList<>(java.util.Arrays.asList("есть", "спать")));
            ok("спать".equals(ranked.get(0)),
                    "следующее слово: контекст поднимает продолжение");
            next.flush();

            NextWords reloaded = new NextWords(dir);
            List<String> saved = reloaded.suggest("проект", 3);
            ok(saved.size() >= 2 && "готов".equals(saved.get(0)),
                    "следующее слово: пары пережили перезапуск");
            List<String> saved3 = reloaded.suggest("я", "хочу", 3);
            ok(!saved3.isEmpty() && "спать".equals(saved3.get(0)),
                    "следующее слово: тройки пережили перезапуск");
            reloaded.clear();
            ok(reloaded.size() == 0, "следующее слово: очистка работает");

            next.learn("привет", "123");
            next.learn("привет!", "мир");
            java.util.List<String> junk = next.suggest("привет", 1);
            ok(junk.isEmpty(),
                    "следующее слово: мусор не запоминается");

            java.io.File[] left = dir.listFiles();
            if (left != null) for (java.io.File f : left) f.delete();
            dir.delete();
        } catch (Exception e) {
            ok(false, "следующее слово: " + e);
        }

        // --- расширенные варианты букв
        List<List<KeyboardLayout.Key>> ruRows = KeyboardLayout.rows(
                "ru", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        KeyboardLayout.Key ruE = key(ruRows, "е");
        KeyboardLayout.Key ruI = key(ruRows, "и");
        KeyboardLayout.Key ruSoft = key(ruRows, "ь");
        ok(ruE != null && contains(ruE.alts, "ё") && contains(ruE.alts, "ѐ")
                        && "ё".equals(ruE.longOutput),
                "RU: у «е» варианты ё и ѐ");
        ok(ruI != null && contains(ruI.alts, "й"),
                "RU: у «и» есть похожая й");
        ok(ruSoft != null && contains(ruSoft.alts, "ъ"),
                "RU: у «ь» есть ъ");
        List<List<KeyboardLayout.Key>> ruCapRows = KeyboardLayout.rows(
                "ru", KeyboardLayout.PAGE_LETTERS, true, false, "→");
        KeyboardLayout.Key ruCapE = key(ruCapRows, "Е");
        ok(ruCapE != null && contains(ruCapE.alts, "Ё")
                        && contains(ruCapE.alts, "ѐ".toUpperCase(Locale.ROOT)),
                "RU: заглавные варианты тоже есть");

        List<List<KeyboardLayout.Key>> enRows = KeyboardLayout.rows(
                "en", KeyboardLayout.PAGE_LETTERS, false, false, "→");
        KeyboardLayout.Key enA = key(enRows, "a");
        KeyboardLayout.Key enE = key(enRows, "e");
        KeyboardLayout.Key enN = key(enRows, "n");
        ok(enA != null && enA.alts.length >= 8
                        && contains(enA.alts, "á") && contains(enA.alts, "ä")
                        && contains(enA.alts, "ą"),
                "EN: у «a» богатый набор диакритики");
        ok(enE != null && contains(enE.alts, "é") && contains(enE.alts, "ë")
                        && contains(enE.alts, "ě"),
                "EN: у «e» есть é, ë и ě");
        ok(enN != null && contains(enN.alts, "ñ"),
                "EN: у «n» есть ñ");
        List<List<KeyboardLayout.Key>> enCapRows = KeyboardLayout.rows(
                "en", KeyboardLayout.PAGE_LETTERS, true, false, "→");
        KeyboardLayout.Key enCapA = key(enCapRows, "A");
        ok(enCapA != null && contains(enCapA.alts, "Á")
                        && contains(enCapA.alts, "Ä"),
                "EN: заглавные диакритики в верхнем регистре");

        KeyboardLayout.Key deA = key(KeyboardLayout.rows(
                "de", KeyboardLayout.PAGE_LETTERS, false, false, "→"), "a");
        ok(deA != null && deA.alts.length >= 2 && "ä".equals(deA.alts[0])
                        && contains(deA.alts, "á"),
                "DE: свой ä первым, затем общие варианты");
        KeyboardLayout.Key frE = key(KeyboardLayout.rows(
                "fr", KeyboardLayout.PAGE_LETTERS, false, false, "→"), "e");
        ok(frE != null && "é".equals(frE.alts[0]) && contains(frE.alts, "è"),
                "FR: свой é первым, затем остальные");
        KeyboardLayout.Key elI = key(KeyboardLayout.rows(
                "el", KeyboardLayout.PAGE_LETTERS, false, false, "→"), "ι");
        ok(elI != null && contains(elI.alts, "ί")
                        && contains(elI.alts, "ϊ"),
                "EL: у ι есть ударение и диерезис");

        boolean variantsClean = true;
        for (String id : KeyboardLayout.letterIds()) {
            if (id.startsWith("custom:")) continue;
            for (KeyboardLayout.Key k : flat(KeyboardLayout.rows(
                    id, KeyboardLayout.PAGE_LETTERS, false, false, "→"))) {
                if (k.action != KeyboardLayout.A_CHAR || k.alts == null) continue;
                if (k.alts.length != k.altLabels.length) variantsClean = false;
                Set<String> seenAlt = new HashSet<>();
                for (int i = 0; i < k.alts.length; i++) {
                    String alt = k.alts[i];
                    if (alt == null || alt.isEmpty()) variantsClean = false;
                    else if (!seenAlt.add(alt) || alt.equals(k.output)) {
                        variantsClean = false;
                    }
                }
            }
        }
        ok(variantsClean,
                "варианты всех раскладок: без пустых, повторов и самой буквы");

        // --- умный автокапс
        ok(WordUtil.sentenceStart("Привет!» "), "после закрывающей кавычки — начало");
        ok(WordUtil.sentenceStart("Он сказал: «Да.» "),
                "после точки внутри кавычек — начало");
        ok(!WordUtil.sentenceStart("«Привет» "),
                "закрывающая кавычка без знака — не начало");
        ok(!WordUtil.sentenceStart("(привет) "),
                "закрывающая скобка без знака — не начало");
        ok(WordUtil.sentenceStart("Привет.  \t"),
                "пробелы и табуляция после точки — начало");
        ok(!WordUtil.sentenceStart("3.14 "),
                "дробное число не считается концом предложения");

        // --- умное переключение раскладок
        ok("привет".equals(LayoutSwitch.translate("ghbdtn", "en", "ru")),
                "EN→RU: ghbdtn -> привет");
        ok("hello".equals(LayoutSwitch.translate("руддщ", "ru", "en")),
                "RU→EN: руддщ -> hello");
        ok("Привет".equals(LayoutSwitch.translate("Ghbdtn", "en", "ru")),
                "EN→RU: регистр сохраняется");
        ok("привет".equals(LayoutSwitch.translate(
                        "ghbdtn", "en_ycuken", "ru")),
                "EN (12/11/10)→RU: ghbdtn -> привет");
        ok(LayoutSwitch.translate("ghbdtn", "de", "ru") == null,
                "неподдерживаемая раскладка не переключается");
        final Set<String> dict = new HashSet<>(Arrays.asList(
                "привет", "hello", "мир", "test"));
        LayoutSwitch.Known known = new LayoutSwitch.Known() {
            @Override public boolean known(String text) {
                return dict.contains(WordUtil.normalize(text));
            }
        };
        LayoutSwitch.Result fixEn = LayoutSwitch.fix("ghbdtn", "en",
                Arrays.asList("ru", "en"), known);
        ok(fixEn != null && "ru".equals(fixEn.lang)
                        && "привет".equals(fixEn.text),
                "умная раскладка: ghbdtn исправляется на привет и RU");
        LayoutSwitch.Result fixRu = LayoutSwitch.fix("руддщ", "ru",
                Arrays.asList("ru", "en"), known);
        ok(fixRu != null && "en".equals(fixRu.lang)
                        && "hello".equals(fixRu.text),
                "умная раскладка: руддщ исправляется на hello и EN");
        LayoutSwitch.Result fixCap = LayoutSwitch.fix("Ghbdtn", "en",
                Arrays.asList("ru", "en"), known);
        ok(fixCap != null && "Привет".equals(fixCap.text),
                "умная раскладка: заглавная сохраняется");
        ok(LayoutSwitch.fix("привет", "ru",
                Arrays.asList("ru", "en"), known) == null,
                "умная раскладка: известное слово не трогается");
        ok(LayoutSwitch.fix("ghbdtn", "en",
                Arrays.asList("en"), known) == null,
                "умная раскладка: выключенный язык не выбирается");
        ok(LayoutSwitch.fix("gh", "en",
                Arrays.asList("ru", "en"), known) == null,
                "умная раскладка: короткие слова не трогаются");
        ok(LayoutSwitch.fix("ghbdtn", "de",
                Arrays.asList("ru", "de"), known) == null,
                "умная раскладка: без физической схемы не гадаем");

        System.out.println(fails == 0 ? "все проверки прошли" : "ПРОВАЛОВ: " + fails);
        if (fails != 0) System.exit(1);
    }
}
