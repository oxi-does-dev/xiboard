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

        // Нижний ряд одинаков на всех страницах, backspace и Enter закреплены.
        int[] pages = {KeyboardLayout.PAGE_LETTERS, KeyboardLayout.PAGE_SYMBOLS,
                KeyboardLayout.PAGE_EMOJI};
        String bottomSignature = null;
        boolean fixedActions = true;
        boolean controlsOnBottom = true;
        for (int page : pages) {
            List<List<KeyboardLayout.Key>> pageRows = KeyboardLayout.rows(
                    "ru", page, false, false, "→");
            List<KeyboardLayout.Key> bottom = pageRows.get(pageRows.size() - 1);
            StringBuilder sig = new StringBuilder();
            boolean hasBackspace = false, hasEnter = false;
            for (KeyboardLayout.Key k : bottom) {
                // Геометрия: вес и фиксированная ширина. Действие клавиши
                // может отличаться (эмодзи/123), но место остаётся тем же.
                sig.append(k.weight).append(':').append(k.fixed).append('|');
                if (k.action == KeyboardLayout.A_BACKSPACE) {
                    hasBackspace = true;
                    if (k.fixed != 48f) fixedActions = false;
                }
                if (k.action == KeyboardLayout.A_ENTER) {
                    hasEnter = true;
                    if (k.fixed != 48f) fixedActions = false;
                }
            }
            if (!hasBackspace || !hasEnter) controlsOnBottom = false;
            if (bottomSignature == null) bottomSignature = sig.toString();
            else if (!bottomSignature.equals(sig.toString())) {
                controlsOnBottom = false;
            }
        }
        ok(fixedActions, "backspace и Enter: фиксированная ширина 48 dp");
        ok(controlsOnBottom,
                "backspace и Enter в нижнем ряду на всех страницах");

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
        KeyboardLayout.removeCustom("test");

        List<List<KeyboardLayout.Key>> sym = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_SYMBOLS, false, false, "→");
        ok(sym.size() == 4, "символы: 4 ряда, как в HeliBoard");
        boolean ruble = false, emojiKey = false, at = false, slash = false;
        boolean digitPercent = false;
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
        ok(emojiKey, "есть переход к эмодзи");

        List<List<KeyboardLayout.Key>> em = KeyboardLayout.rows("ru", KeyboardLayout.PAGE_EMOJI, false, false, "→");
        int emojiCount = 0;
        for (int i = 0; i < 4; i++) {
            for (KeyboardLayout.Key k : em.get(i)) {
                if (k.action == KeyboardLayout.A_CHAR && !k.label.isEmpty()) emojiCount++;
            }
        }
        ok(em.size() == 5 && emojiCount == 32, "эмодзи: 32 штуки + управление");

        // --- словарь
        List<String> lines = new ArrayList<>();
        lines.addAll(Files.readAllLines(Paths.get("assets/ru_words.txt"),
                StandardCharsets.UTF_8));
        lines.addAll(Files.readAllLines(Paths.get("assets/en_words.txt"),
                StandardCharsets.UTF_8));
        lines.addAll(Files.readAllLines(Paths.get("assets/el_words.txt"),
                StandardCharsets.UTF_8));
        WordList wl = new WordList();
        wl.load(lines);
        ok(wl.size() >= 55000, "словарь: " + wl.size() + " слов");
        ok(wl.isKnown("привет") && wl.isKnown("молоко") && wl.isKnown("hello"),
                "частые слова на месте");
        ok(!wl.isKnown("малоко"), "опечатки в словаре нет");
        ok(wl.isKnown("είναι") && wl.isKnown("ειναι"),
                "греческое слово находится без ударений");

        List<String> g1 = wl.suggest("ειν", 3, new HashMap<String,Integer>());
        ok(!g1.isEmpty() && WordUtil.fold(g1.get(0)).startsWith("ειν"),
                "греческая подсказка: " + (g1.isEmpty() ? "нет" : g1.get(0)));

        Map<String,Integer> none = new HashMap<>();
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
        ok(wl.correct("привет", none) == null, "правильное слово не трогаем");
        ok(wl.correct("телефон", none) == null, "частое слово не трогаем");
        ok(wl.correct("аааа", none) == null, "мусор не исправляем");

        String fix = wl.correct("малоко", none);
        ok(fix != null && fix.charAt(0) == 'м', "автозамена не меняет первую букву");

        System.out.println(fails == 0 ? "все проверки прошли" : "ПРОВАЛОВ: " + fails);
        if (fails != 0) System.exit(1);
    }
}
