package ru.oxi.xiboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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

    static final class Key {
        final String label;
        final String output;
        final int action;
        final float weight;
        final String longLabel;
        final String longOutput;
        final int icon;
        /** Ширина в dp для клавиш, которые не должны меняться между страницами. */
        final float fixed;

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon) {
            this(action, label, output, weight, longLabel, longOutput, icon, 0f);
        }

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon,
            float fixedDp) {
            this.action = action;
            this.label = label == null ? "" : label;
            this.output = output == null ? "" : output;
            this.weight = weight;
            this.longLabel = longLabel;
            this.longOutput = longOutput;
            this.icon = icon;
            this.fixed = Math.max(0f, fixedDp);
        }
    }

    static final class Lang {
        final String id;
        final String name;
        final String locale;
        final String shortName;
        final boolean shift;
        final boolean dictionary;
        final String[] rows;
        final Map<Character, String> longPress;

        Lang(String id, String name, String locale, String shortName,
             boolean shift, boolean dictionary, String[] rows,
             Map<Character, String> longPress) {
            this.id = id;
            this.name = name;
            this.locale = locale;
            this.shortName = shortName;
            this.shift = shift;
            this.dictionary = dictionary;
            this.rows = rows;
            this.longPress = longPress;
        }
    }

    /** Пользовательская раскладка: строки уже содержат все клавиши. */
    static final class Custom {
        final String id;
        final String name;
        final boolean shift;
        final List<List<Key>> rows;

        Custom(String id, String name, boolean shift, List<List<Key>> rows) {
            this.id = id;
            this.name = name;
            this.shift = shift;
            this.rows = rows == null ? new ArrayList<List<Key>>() : rows;
        }
    }

    private static final LinkedHashMap<String, Lang> LANGS = new LinkedHashMap<>();
    private static final LinkedHashMap<String, Custom> CUSTOMS = new LinkedHashMap<>();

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

    static {
        add(new Lang("ru", "Русский", "ru_RU", "РУ", true, true,
                new String[]{"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю"},
                lp("е", "ё")));

        // Раскладка из HeliBoard: русская студенческая (31 буква, без ё и ъ).
        add(new Lang("ru_student", "Русский (Студенческая)", "ru_RU", "РУС",
                true, true,
                new String[]{"яшертыуиопэ", "асдфгчйклжщ", "зхцвбнмью"},
                lp("е", "ё", "ь", "ъ")));

        add(new Lang("en", "English", "en_US", "EN", true, true,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        // Английский вариант с геометрией ЙЦУКЕН: 12 / 11 / 10 клавиш.
        add(new Lang("en_ycuken", "English (YCUKEN layout)", "en_US", "YC",
                true, true,
                new String[]{"qwertyuiop[]", "asdfghjkl;'", "zxcvbnm,./"},
                lp()));

        add(new Lang("uk", "Українська", "uk_UA", "УК", true, false,
                new String[]{"йцукенгшщзхї", "фівапролджє", "ячсмитьбюґ"},
                lp("г", "ґ", "е", "є", "и", "і")));

        add(new Lang("be", "Беларуская", "be_BY", "БЕ", true, false,
                new String[]{"йцукенгшўзх", "фывапролджэ", "ячсмітьбю"},
                lp("е", "ё")));

        add(new Lang("kk", "Қазақша", "kk_KZ", "ҚЗ", true, false,
                new String[]{"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю",
                        "әіңғүұқөһ"},
                lp("е", "ё")));

        add(new Lang("sr", "Српски", "sr_RS", "СР", true, false,
                new String[]{"љњертзуиопшђ", "асдфгхјклчћ", "џцвбнмж"},
                lp()));

        add(new Lang("bg", "Български", "bg_BG", "БГ", true, false,
                new String[]{"йцукенгшщзхъ", "фвапролдж", "ячсмитьбю"},
                lp()));

        add(new Lang("el", "Ελληνικά", "el_GR", "ΕΛ", true, true,
                new String[]{"ερτυθιοπ", "ασδφγηξκλ", "ζχψωβνμς"},
                lp("σ", "ς", "α", "ά", "ε", "έ", "η", "ή", "ι", "ί",
                        "ο", "ό", "υ", "ύ", "ω", "ώ")));

        add(new Lang("de", "Deutsch", "de_DE", "DE", true, false,
                new String[]{"qwertzuiopü", "asdfghjklöä", "yxcvbnmß"},
                lp("a", "ä", "o", "ö", "u", "ü", "s", "ß")));

        add(new Lang("fr", "Français", "fr_FR", "FR", true, false,
                new String[]{"azertyuiop", "qsdfghjklm", "wxcvbn"},
                lp("e", "é", "a", "à", "c", "ç", "u", "ù", "o", "ô")));

        add(new Lang("es", "Español", "es_ES", "ES", true, false,
                new String[]{"qwertyuiop", "asdfghjklñ", "zxcvbnm"},
                lp("n", "ñ", "a", "á", "e", "é", "i", "í", "o", "ó", "u", "ú")));

        add(new Lang("it", "Italiano", "it_IT", "IT", true, false,
                new String[]{"qwertyuiop", "asdfghjklòà", "zxcvbnmù"},
                lp("a", "à", "e", "è", "i", "ì", "o", "ò", "u", "ù")));

        add(new Lang("pt", "Português", "pt_PT", "PT", true, false,
                new String[]{"qwertyuiop", "asdfghjklç", "zxcvbnm"},
                lp("a", "ã", "c", "ç", "e", "é", "i", "í", "o", "õ", "u", "ú")));

        add(new Lang("tr", "Türkçe", "tr_TR", "TR", true, false,
                new String[]{"qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç"},
                lp()));

        add(new Lang("pl", "Polski", "pl_PL", "PL", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm",
                        "ąćęłńóśźż"},
                lp()));

        add(new Lang("cs", "Čeština", "cs_CZ", "CS", true, false,
                new String[]{"qwertzuiopú", "asdfghjklů", "yxcvbnm",
                        "ěščřžýáíé"},
                lp("d", "ď", "t", "ť", "n", "ň", "o", "ó", "u", "ú")));

        add(new Lang("sk", "Slovenčina", "sk_SK", "SK", true, false,
                new String[]{"qwertzuiopú", "asdfghjklô", "yxcvbnm",
                        "äčďéíĺľň"},
                lp("d", "ď", "t", "ť", "n", "ň", "o", "ó", "u", "ú")));

        add(new Lang("hu", "Magyar", "hu_HU", "HU", true, false,
                new String[]{"qwertzuiopú", "asdfghjkléá", "yxcvbnm",
                        "íóöőüű"},
                lp()));

        add(new Lang("ro", "Română", "ro_RO", "RO", true, false,
                new String[]{"qwertyuiop", "asdfghjklș", "zxcvbnm",
                        "ăâîț"},
                lp()));

        add(new Lang("sv", "Svenska", "sv_SE", "SV", true, false,
                new String[]{"qwertyuiopå", "asdfghjklöä", "zxcvbnm"},
                lp()));

        add(new Lang("no", "Norsk", "nb_NO", "NO", true, false,
                new String[]{"qwertyuiopå", "asdfghjkløæ", "zxcvbnm"},
                lp()));

        add(new Lang("da", "Dansk", "da_DK", "DA", true, false,
                new String[]{"qwertyuiopå", "asdfghjklæø", "zxcvbnm"},
                lp()));

        add(new Lang("fi", "Suomi", "fi_FI", "FI", true, false,
                new String[]{"qwertyuiopå", "asdfghjklöä", "zxcvbnm"},
                lp()));

        add(new Lang("nl", "Nederlands", "nl_NL", "NL", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        add(new Lang("is", "Íslenska", "is_IS", "IS", true, false,
                new String[]{"qwertyuiopð", "asdfghjklæ", "zxcvbnmöþ"},
                lp("a", "á", "e", "é", "i", "í", "o", "ó", "u", "ú", "y", "ý")));

        add(new Lang("eo", "Esperanto", "eo", "EO", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm",
                        "ĉĝĥĵŝŭ"},
                lp()));

        add(new Lang("cy", "Cymraeg", "cy_GB", "CY", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp("a", "â", "e", "ê", "i", "î", "o", "ô", "u", "û",
                        "w", "ŵ", "y", "ŷ")));

        add(new Lang("vi", "Tiếng Việt", "vi_VN", "VI", true, false,
                new String[]{"qwertyuiopđ", "asdfghjkl", "zxcvbnm",
                        "ăâêôơư"},
                lp()));

        add(new Lang("id", "Bahasa Indonesia", "id_ID", "ID", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        add(new Lang("ms", "Bahasa Melayu", "ms_MY", "MS", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        add(new Lang("tl", "Filipino", "fil_PH", "FIL", true, false,
                new String[]{"qwertyuiop", "asdfghjklñ", "zxcvbnm"},
                lp("n", "ñ")));

        add(new Lang("sw", "Kiswahili", "sw_KE", "SW", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        add(new Lang("ca", "Català", "ca_ES", "CA", true, false,
                new String[]{"qwertyuiop", "asdfghjklç", "zxcvbnm"},
                lp("a", "à", "e", "è", "i", "í", "o", "ò", "u", "ú")));

        add(new Lang("gl", "Galego", "gl_ES", "GL", true, false,
                new String[]{"qwertyuiop", "asdfghjklñ", "zxcvbnm"},
                lp("n", "ñ")));

        add(new Lang("eu", "Euskara", "eu_ES", "EU", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        add(new Lang("ga", "Gaeilge", "ga_IE", "GA", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp("a", "á", "e", "é", "i", "í", "o", "ó", "u", "ú")));

        add(new Lang("sq", "Shqip", "sq_AL", "SQ", true, false,
                new String[]{"qwertyuiopç", "asdfghjklë", "zxcvbnm"},
                lp()));

        add(new Lang("hr", "Hrvatski", "hr_HR", "HR", true, false,
                new String[]{"qwertzuiopšđ", "asdfghjklčć", "yxcvbnmž"},
                lp()));

        add(new Lang("sl", "Slovenščina", "sl_SI", "SL", true, false,
                new String[]{"qwertzuiopš", "asdfghjklč", "yxcvbnm"},
                lp()));

        add(new Lang("lt", "Lietuvių", "lt_LT", "LT", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm",
                        "ąčęėįšųūž"},
                lp()));

        add(new Lang("lv", "Latviešu", "lv_LV", "LV", true, false,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp("a", "ā", "c", "č", "e", "ē", "g", "ģ", "i", "ī",
                        "k", "ķ", "l", "ļ", "n", "ņ", "s", "š", "u", "ū",
                        "z", "ž")));

        add(new Lang("et", "Eesti", "et_EE", "ET", true, false,
                new String[]{"qwertyuiopüõ", "asdfghjklöä", "zxcvbnm"},
                lp("s", "š", "z", "ž")));

        add(new Lang("az", "Azərbaycanca", "az_AZ", "AZ", true, false,
                new String[]{"qüertyuiopöğ", "asdfghjkləı", "zxcvbnmçş"},
                lp()));

        add(new Lang("ar", "العربية", "ar", "AR", false, false,
                new String[]{"ضصثقفغعهخحج", "شسيبلاتنمكط", "ئءؤرىةوزظ"},
                lp()));

        add(new Lang("he", "עברית", "he_IL", "HE", false, false,
                new String[]{"קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ"},
                lp()));

        add(new Lang("fa", "فارسی", "fa_IR", "FA", false, false,
                new String[]{"ضصثقفغعهخحجچ", "شسیبلاتنمکگ", "ظطزرذدپوژ"},
                lp()));

        add(new Lang("ka", "ქართული", "ka_GE", "KA", false, false,
                new String[]{"ქწერტყუიოპ", "ასდფგჰჯკლ", "ზხცვბნმ",
                        "თჟღშჩძჭ"},
                lp()));

        add(new Lang("mk", "Македонски", "mk_MK", "MK", true, false,
                new String[]{"љњертѕуиопш", "асдфгхјклчќ", "зџцвбнмѓж"},
                lp()));

        add(new Lang("ky", "Кыргызча", "ky_KG", "КЫ", true, false,
                new String[]{"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю",
                        "ңөү"},
                lp("е", "ё")));

        add(new Lang("mn", "Монгол", "mn_MN", "МН", true, false,
                new String[]{"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю",
                        "өү"},
                lp("е", "ё")));

        add(new Lang("tg", "Тоҷикӣ", "tg_TJ", "ТҶ", true, false,
                new String[]{"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю",
                        "ғӣқӯҳҷ"},
                lp("е", "ё")));

        add(new Lang("ipa", "МФА (IPA)", "und", "МФА", false, false,
                new String[]{"pbtdkɡʔ", "mnŋfvθðszʃʒ", "hlrjw",
                        "iɪeɛæaɑɒɔoʊuʌəɜ", "ˈˌːˑ.|‖‿"},
                lp()));
    }

    private KeyboardLayout() {
    }

    private static void add(Lang lang) {
        LANGS.put(lang.id, lang);
    }

    private static Map<Character, String> lp(String... pairs) {
        Map<Character, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (pairs[i] != null && !pairs[i].isEmpty()) {
                map.put(pairs[i].charAt(0), pairs[i + 1]);
            }
        }
        return map;
    }

    static List<String> letterIds() {
        List<String> ids = new ArrayList<>(LANGS.keySet());
        for (String id : CUSTOMS.keySet()) ids.add("custom:" + id);
        return ids;
    }

    static String name(String id) {
        Custom c = custom(id);
        if (c != null) return c.name;
        Lang l = LANGS.get(id);
        return l == null ? "Русский" : l.name;
    }

    static String shortName(String id) {
        Custom c = custom(id);
        if (c != null) {
            String n = c.name == null ? "" : c.name.trim();
            return n.isEmpty() ? "СВ" : n.substring(0, Math.min(3, n.length()));
        }
        Lang l = LANGS.get(id);
        return l == null ? "РУ" : l.shortName;
    }

    static boolean hasDictionary(String id) {
        Lang l = LANGS.get(id);
        return l != null && l.dictionary;
    }

    /** Локаль для распознавания речи: ru_RU, en_US, el_GR и т. п. */
    static String locale(String id) {
        Lang l = LANGS.get(id);
        return l == null ? Locale.getDefault().toString() : l.locale;
    }

    static void putCustom(Custom custom) {
        if (custom != null && custom.id != null) CUSTOMS.put(custom.id, custom);
    }

    static void removeCustom(String id) {
        if (id != null) CUSTOMS.remove(id);
    }

    static void clearCustoms() {
        CUSTOMS.clear();
    }

    static List<Custom> customs() {
        return new ArrayList<>(CUSTOMS.values());
    }

    static Custom custom(String id) {
        if (id == null) return null;
        if (id.startsWith("custom:")) return CUSTOMS.get(id.substring("custom:".length()));
        return CUSTOMS.get(id);
    }

    static List<List<Key>> rows(String lang, int page, boolean shift,
                                boolean numberRow, String enterLabel) {
        if (page == PAGE_SYMBOLS) return symbols(shortName(lang), enterLabel);
        if (page == PAGE_EMOJI) return emoji(shortName(lang), enterLabel);

        Custom custom = custom(lang);
        if (custom != null) return customRows(custom, shift, numberRow, enterLabel);

        Lang l = LANGS.get(lang);
        if (l == null) l = LANGS.get("ru");
        return letters(l, shift, numberRow, enterLabel);
    }

    private static List<List<Key>> letters(Lang lang, boolean shift,
                                           boolean numberRow, String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (numberRow) rows.add(digits(shift));

        for (int r = 0; r < lang.rows.length; r++) {
            boolean last = r == lang.rows.length - 1;
            List<Key> row = new ArrayList<>();
            if (last && lang.shift) {
                row.add(new Key(A_SHIFT, "\u2191", "", 1.4f, null, null,
                        ICON_NONE, 48f));
            }
            row.addAll(letterRow(lang, lang.rows[r], shift));
            rows.add(row);
        }

        rows.add(bottomRow(PAGE_LETTERS, lang.shortName, enterLabel));
        return rows;
    }

    private static List<Key> letterRow(Lang lang, String letters, boolean shift) {
        List<Key> row = new ArrayList<>();
        for (int i = 0; i < letters.length(); i++) {
            char c = letters.charAt(i);
            String label = String.valueOf(shift ? Character.toUpperCase(c) : c);
            String longLabel = null;
            String longOutput = null;
            String extra = lang.longPress.get(c);
            if (extra != null) {
                longLabel = shift ? extra.toUpperCase(Locale.ROOT) : extra;
                longOutput = longLabel;
            }
            row.add(new Key(A_CHAR, label, label, 1f,
                    longLabel, longOutput, ICON_NONE));
        }
        return row;
    }

    /**
     * Нижний ряд одинаков на всех страницах. Клавиши управления получают
     * фиксированную ширину, поэтому backspace и Enter не переезжают при
     * переключении букв, символов и эмодзи.
     */
    private static List<Key> bottomRow(int page, String langShort,
                                       String enterLabel) {
        List<Key> row = new ArrayList<>();
        if (page == PAGE_LETTERS) {
            row.add(new Key(A_SYMBOLS, "123", "", 1.0f, null, null, ICON_NONE));
        } else {
            row.add(new Key(A_ABC, "\u0410\u0411\u0412", "", 1.0f,
                    null, null, ICON_NONE));
        }
        row.add(new Key(A_LANG, langShort, "", 1.0f, null, null, ICON_NONE));
        row.add(ch(",", 0.8f));
        row.add(new Key(A_SPACE, "\u043F\u0440\u043E\u0431\u0435\u043B", " ",
                4.0f, null, null, ICON_NONE));
        row.add(ch(".", 0.8f));
        if (page == PAGE_EMOJI) {
            row.add(new Key(A_SYMBOLS, "123", "", 0.9f, null, null, ICON_NONE));
        } else {
            row.add(new Key(A_EMOJI, "", "", 0.9f, null, null, ICON_EMOJI));
        }
        row.add(new Key(A_BACKSPACE, "\u2190", "", 1.0f, null, null,
                ICON_NONE, 48f));
        row.add(new Key(A_ENTER, label(enterLabel, "\u2192"), "",
                1.0f, null, null, ICON_NONE, 48f));
        return row;
    }

    private static List<List<Key>> customRows(Custom custom, boolean shift,
                                               boolean numberRow, String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (numberRow) rows.add(digits(shift));

        for (List<Key> source : custom.rows) {
            List<Key> row = new ArrayList<>();
            for (Key key : source) row.add(shift ? shifted(key) : key);
            rows.add(row);
        }

        boolean space = false, enter = false, backspace = false, shiftKey = false;
        for (List<Key> row : rows) {
            for (Key key : row) {
                if (key.action == A_SPACE) space = true;
                else if (key.action == A_ENTER) enter = true;
                else if (key.action == A_BACKSPACE) backspace = true;
                else if (key.action == A_SHIFT) shiftKey = true;
            }
        }
        if (custom.shift && !shiftKey && !rows.isEmpty()) {
            rows.get(rows.size() - 1).add(0,
                    new Key(A_SHIFT, "\u2191", "", 1.4f, null, null,
                            ICON_NONE, 48f));
        }
        if (!space || !enter || !backspace) {
            List<Key> controls = new ArrayList<>();
            controls.add(new Key(A_SYMBOLS, "123", "", 1.2f, null, null, ICON_NONE));
            controls.add(new Key(A_LANG, shortName(custom.id), "", 1.2f,
                    null, null, ICON_NONE));
            if (!space) {
                controls.add(new Key(A_SPACE, "пробел", " ", 4.2f,
                        null, null, ICON_NONE));
            }
            if (!backspace) {
                controls.add(new Key(A_BACKSPACE, "\u2190", "", 1.0f,
                        null, null, ICON_NONE, 48f));
            }
            if (!enter) {
                controls.add(new Key(A_ENTER, label(enterLabel, "\u2192"), "",
                        1.0f, null, null, ICON_NONE, 48f));
            }
            rows.add(controls);
        }
        return rows;
    }

    private static Key shifted(Key key) {
        if (key.action != A_CHAR || key.label.isEmpty()) return key;
        String label = key.label.toUpperCase(Locale.ROOT);
        String output = key.output.toUpperCase(Locale.ROOT);
        String longLabel = key.longLabel == null
                ? null : key.longLabel.toUpperCase(Locale.ROOT);
        String longOutput = key.longOutput == null
                ? null : key.longOutput.toUpperCase(Locale.ROOT);
        return new Key(key.action, label, output, key.weight,
                longLabel, longOutput, key.icon, key.fixed);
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

    private static List<List<Key>> symbols(String langShort, String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();

        // Раскладка символов HeliBoard: цифры, затем два ряда знаков.
        // Верхний ряд символов HeliBoard уходит в долгие нажатия цифр.
        rows.add(symbolDigits());
        rows.add(symRow(
                new String[]{"@", "#", "\u20BD", "_", "&", "-", "+",
                        "(", ")", "/"},
                new String[]{"\u00A9", "\u2116", "\u20AC", "%",
                        "\u00A7", "\u2014", "\u00B1", "\u00AB",
                        "\u00BB", "\u00F7"}));
        rows.add(symRow(
                new String[]{"*", "\"", "'", ":", ";", "!", "?"},
                new String[]{"\u00D7", "\u201C", "\u2019", "\u2026",
                        "\u00B7", "\u00A1", "\u00BF"}));

        rows.add(bottomRow(PAGE_SYMBOLS, langShort, enterLabel));
        return rows;
    }

    /** Цифры с верхним рядом символов HeliBoard в долгом нажатии. */
    private static List<Key> symbolDigits() {
        String[] alt = {"%", "\\", "|", "=", "[", "]", "<", ">",
                "{", "}"};
        List<Key> row = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String d = String.valueOf((i + 1) % 10);
            row.add(new Key(A_CHAR, d, d, 1f, alt[i], alt[i], ICON_NONE));
        }
        return row;
    }

    private static List<Key> symRow(String[] labels, String[] alt) {
        List<Key> row = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            String a = i < alt.length ? alt[i] : null;
            row.add(new Key(A_CHAR, labels[i], labels[i], 1f, a, a, ICON_NONE));
        }
        return row;
    }

    private static List<List<Key>> emoji(String langShort, String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        for (int r = 0; r < 4; r++) {
            List<Key> row = new ArrayList<>();
            for (int c = 0; c < 8; c++) {
                String e = EMOJI[r * 8 + c];
                row.add(new Key(A_CHAR, e, e, 1f, null, null, ICON_NONE));
            }
            rows.add(row);
        }

        rows.add(bottomRow(PAGE_EMOJI, langShort, enterLabel));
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
