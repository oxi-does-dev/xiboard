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
    static final int PAGE_SYMBOLS2 = 3;

    static final int A_CHAR = 1;
    static final int A_SHIFT = 2;
    static final int A_BACKSPACE = 3;
    static final int A_ENTER = 4;
    static final int A_SPACE = 5;
    static final int A_LANG = 6;
    static final int A_SYMBOLS = 7;
    static final int A_ABC = 8;
    static final int A_EMOJI = 9;
    static final int A_SYMBOLS2 = 10;
    static final int A_SYMBOLS1 = 11;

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
        /** Необязательный цвет фона (0 — из темы). */
        final int fillColor;
        /** Необязательный цвет текста (0 — из темы). */
        final int textColor;
        /** Необязательный размер текста в процентах (0 — общий). */
        final int textSize;
        /** Все варианты долгого нажатия. null/пусто — вариантов нет. */
        final String[] alts;
        /** Надписи вариантов долгого нажатия (обычно совпадают с alts). */
        final String[] altLabels;

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon) {
            this(action, label, output, weight, longLabel, longOutput, icon, 0f);
        }

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon,
            float fixedDp) {
            this(action, label, output, weight, longLabel, longOutput, icon,
                    fixedDp, 0, 0, 0);
        }

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon,
            float fixedDp, int fillColor, int textColor, int textSize) {
            this(action, label, output, weight, longLabel, longOutput, icon,
                    fixedDp, fillColor, textColor, textSize,
                    longLabel == null || longLabel.isEmpty()
                            ? (longOutput == null || longOutput.isEmpty()
                                    ? new String[0] : new String[]{longOutput})
                            : new String[]{longLabel},
                    longOutput == null || longOutput.isEmpty()
                            ? new String[0] : new String[]{longOutput});
        }

        Key(int action, String label, String output,
            float weight, String longLabel, String longOutput, int icon,
            float fixedDp, int fillColor, int textColor, int textSize,
            String[] altLabels, String[] altOutputs) {
            this.action = action;
            this.label = label == null ? "" : label;
            this.output = output == null ? "" : output;
            this.weight = weight;
            this.longLabel = longLabel;
            this.longOutput = longOutput;
            this.icon = icon;
            this.fixed = Math.max(0f, fixedDp);
            this.fillColor = fillColor;
            this.textColor = textColor;
            this.textSize = textSize;
            this.alts = altOutputs == null ? new String[0] : altOutputs.clone();
            this.altLabels = altLabels == null ? new String[0] : altLabels.clone();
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
        /** Свои страницы: 1 — символы, 2 — эмодзи, 3 — #+=. */
        final Map<Integer, List<List<Key>>> pages;
        /**
         * true — старые/импортированные раскладки, которым можно дописать
         * управляющие клавиши и нижний ряд. false — раскладка из редактора:
         * ровно те ряды и клавиши, которые сохранил пользователь.
         */
        final boolean autoFill;
        /**
         * Встроенный язык, чей словарь использовать для подсказок и
         * автозамены. null — раскладка без словаря. Благодаря этому копия
         * встроенной раскладки не теряет подсказки.
         */
        final String dict;

        Custom(String id, String name, boolean shift, List<List<Key>> rows) {
            this(id, name, shift, rows, null, true, null);
        }

        Custom(String id, String name, boolean shift, List<List<Key>> rows,
               Map<Integer, List<List<Key>>> pages) {
            this(id, name, shift, rows, pages, true, null);
        }

        Custom(String id, String name, boolean shift, List<List<Key>> rows,
               Map<Integer, List<List<Key>>> pages, boolean autoFill) {
            this(id, name, shift, rows, pages, autoFill, null);
        }

        Custom(String id, String name, boolean shift, List<List<Key>> rows,
               Map<Integer, List<List<Key>>> pages, boolean autoFill, String dict) {
            this.id = id;
            this.name = name;
            this.shift = shift;
            this.rows = rows == null ? new ArrayList<List<Key>>() : rows;
            this.pages = new LinkedHashMap<>();
            if (pages != null) {
                for (Map.Entry<Integer, List<List<Key>>> e : pages.entrySet()) {
                    if (e.getKey() == null || e.getKey() == PAGE_LETTERS) continue;
                    if (e.getValue() == null || e.getValue().isEmpty()) continue;
                    this.pages.put(e.getKey(), e.getValue());
                }
            }
            this.autoFill = autoFill;
            this.dict = dict == null || dict.trim().isEmpty() ? null : dict.trim();
        }

        List<List<Key>> page(int page) {
            return pages.get(page);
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
            "\uD83D\uDC99", "\uD83E\uDD0D", "\uD83D\uDE34", "\uD83E\uDD73",
            "\uD83D\uDE0A", "\uD83D\uDE18", "\uD83D\uDE1C", "\uD83E\uDD17",
            "\uD83E\uDD29", "\uD83D\uDE07", "\uD83C\uDF08", "\uD83C\uDF40",
            "\uD83C\uDF81", "\uD83C\uDFC6", "\u26A1", "\uD83D\uDCA1",
            "\uD83C\uDFB5", "\uD83C\uDF4E", "\uD83D\uDC31", "\uD83C\uDF3B",
            "\uD83D\uDC36", "\uD83D\uDC3C", "\uD83E\uDD8A", "\uD83D\uDC38",
            "\uD83C\uDF38", "\uD83C\uDF1F", "\uD83C\uDF88", "\uD83C\uDFB8",
            "\u26BD", "\uD83C\uDFC0", "\uD83C\uDF69", "\uD83C\uDF53"
    };

    static {
        add(new Lang("ru", "Русский", "ru_RU", "РУ", true, true,
                new String[]{"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю"},
                lp("е", "ё ѐ", "и", "й", "ь", "ъ", "г", "ґ",
                        "у", "ў", "о", "ө", "к", "қ", "н", "ң", "х", "һ")));

        // Раскладка из HeliBoard: русская студенческая (31 буква, без ё и ъ).
        add(new Lang("ru_student", "Русский (студенческая)", "ru_RU", "РУС",
                true, true,
                new String[]{"яшертыуиопэ", "асдфгчйклжщ", "зхцвбнмью"},
                lp("е", "ё ѐ", "ь", "ъ", "и", "й", "г", "ґ")));

        add(new Lang("en", "English", "en_US", "EN", true, true,
                new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"},
                lp()));

        // Английский вариант с широкой геометрией: 12 / 11 / 10 клавиш.
        add(new Lang("en_ycuken", "English (12/11/10)", "en_US", "EN+",
                true, true,
                new String[]{"qwertyuiop[]", "asdfghjkl;'", "zxcvbnm,./"},
                lp()));

        add(new Lang("uk", "Українська", "uk_UA", "УК", true, false,
                new String[]{"йцукенгшщзхї", "фівапролджє", "ячсмитьбюґ"},
                lp("г", "ґ", "е", "ё", "и", "і")));

        add(new Lang("be", "Беларуская", "be_BY", "БЕ", true, false,
                new String[]{"йцукенгшўзх", "фывапролджэ", "ячсмітьбю"},
                lp("е", "ё", "г", "ґ", "и", "й", "ь", "ъ")));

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
                lp("σ", "ς", "α", "ά", "ε", "έ", "η", "ή",
                        "ι", "ί ϊ", "ο", "ό", "υ", "ύ ϋ", "ω", "ώ")));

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

    /**
     * Общие варианты для латинских букв: диакритика и похожие символы.
     * Свои варианты языка (например, ä/ö/ü в немецком) идут первыми,
     * затем добавляются общие без повторов.
     */
    private static final Map<Character, String> LATIN_VARIANTS =
            new LinkedHashMap<>();

    static {
        String[][] rows = {
                {"a", "á à â ä ã å ā ă ą"},
                {"b", "ḃ"},
                {"c", "ç ć ĉ ċ č"},
                {"d", "ď đ"},
                {"e", "é è ê ë ē ĕ ė ę ě"},
                {"f", "ḟ"},
                {"g", "ĝ ğ ģ"},
                {"h", "ĥ ħ"},
                {"i", "í ì î ï ī ĭ į ǐ"},
                {"j", "ĵ"},
                {"k", "ķ"},
                {"l", "ĺ ļ ľ ł"},
                {"m", "ṁ"},
                {"n", "ñ ń ņ ň"},
                {"o", "ó ò ô ö õ ø ō ŏ ő"},
                {"p", "ṗ"},
                {"r", "ŕ ř"},
                {"s", "ś ŝ š ş"},
                {"t", "ť ţ ŧ"},
                {"u", "ú ù û ü ū ŭ ů ű ų"},
                {"v", "ṽ"},
                {"w", "ŵ ẅ"},
                {"x", "ẋ"},
                {"y", "ý ÿ ŷ"},
                {"z", "ź ż ž"}
        };
        for (String[] row : rows) {
            LATIN_VARIANTS.put(row[0].charAt(0), row[1]);
        }
    }

    /** Все варианты долгого нажатия для буквы: свои, затем общие латинские. */
    static String[] variants(Lang lang, char c) {
        List<String> out = new ArrayList<>();
        addVariants(out, c, lang == null ? null : lang.longPress.get(c));
        if (c >= 'a' && c <= 'z') addVariants(out, c, LATIN_VARIANTS.get(c));
        return out.toArray(new String[0]);
    }

    private static void addVariants(List<String> out, char base, String raw) {
        if (raw == null || raw.isEmpty()) return;
        for (String part : raw.trim().split("\\s+")) {
            if (part.isEmpty() || part.equals(String.valueOf(base))) continue;
            if (!out.contains(part)) out.add(part);
        }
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
        Custom c = custom(id);
        if (c != null) {
            Lang l = c.dict == null ? null : LANGS.get(c.dict);
            return l != null && l.dictionary;
        }
        Lang l = LANGS.get(id);
        return l != null && l.dictionary;
    }

    /** Встроенный язык словаря для подсказок и автозамены. */
    static String dictionaryLang(String id) {
        Custom c = custom(id);
        if (c != null && c.dict != null) return c.dict;
        return id;
    }

    /** Есть ли у раскладки заглавные буквы. */
    static boolean shift(String id) {
        Custom c = custom(id);
        if (c != null) return c.shift;
        Lang l = LANGS.get(id);
        return l == null || l.shift;
    }

    /** Локаль для распознавания речи: ru_RU, en_US, el_GR и т. п. */
    static String locale(String id) {
        Custom c = custom(id);
        if (c != null && c.dict != null) {
            Lang dictLang = LANGS.get(c.dict);
            if (dictLang != null) return dictLang.locale;
        }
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
        return rows(lang, page, shift, numberRow, enterLabel, null);
    }

    static List<List<Key>> rows(String lang, int page, boolean shift,
                                boolean numberRow, String enterLabel,
                                List<String> emojiRecent) {
        Custom custom = custom(lang);
        if (custom != null && page != PAGE_LETTERS) {
            List<List<Key>> own = custom.page(page);
            if (own != null && !own.isEmpty()) {
                return customPageRows(custom, page, own, shift, numberRow, enterLabel);
            }
        }

        int content = contentRows(lang, numberRow);
        if (page == PAGE_SYMBOLS) {
            return symbols(content, shortName(lang), enterLabel);
        }
        if (page == PAGE_SYMBOLS2) {
            return symbols2(content, shortName(lang), enterLabel);
        }
        if (page == PAGE_EMOJI) {
            return emoji(content, shortName(lang), enterLabel, emojiRecent);
        }

        if (custom != null) return customRows(custom, shift, numberRow, enterLabel);

        Lang l = LANGS.get(lang);
        if (l == null) l = LANGS.get("ru");
        return letters(l, shift, numberRow, enterLabel);
    }

    /** Сколько рядов занимает содержимое страницы, без нижнего ряда. */
    private static int contentRows(String lang, boolean numberRow) {
        int n;
        Custom c = custom(lang);
        if (c != null) {
            n = c.rows.size();
            // Если в своей раскладке уже есть пробел, Enter и backspace,
            // её последний ряд и есть нижний. Иначе xiboard добавляет
            // стандартный нижний ряд, и он не считается содержимым.
            // У раскладки из редактора все страницы уже заданы явно,
            // поэтому для встроенной страницы оставляем место под её
            // собственный нижний ряд.
            if (!c.autoFill || usesOwnBottom(c)) n--;
        } else {
            Lang l = LANGS.get(lang);
            if (l == null) l = LANGS.get("ru");
            n = l.rows.length;
        }
        if (numberRow) n++;
        return Math.max(1, n);
    }

    private static boolean hasControls(Custom custom) {
        boolean space = false, enter = false, backspace = false;
        for (List<Key> row : custom.rows) {
            for (Key key : row) {
                if (key.action == A_SPACE) space = true;
                else if (key.action == A_ENTER) enter = true;
                else if (key.action == A_BACKSPACE) backspace = true;
            }
        }
        return space && enter && backspace;
    }

    /** Своя раскладка сама заканчивается нижним рядом, без добавки. */
    private static boolean usesOwnBottom(Custom custom) {
        return custom.rows.size() > 1 && hasControls(custom);
    }

    private static List<List<Key>> letters(Lang lang, boolean shift,
                                           boolean numberRow, String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (numberRow) rows.add(digits(shift));

        for (int r = 0; r < lang.rows.length; r++) {
            boolean last = r == lang.rows.length - 1;
            List<Key> row = new ArrayList<>();
            if (last && lang.shift) {
                // Одно место в сетке ряда, как у букв: Shift и Backspace
                // больше не отнимают ширину у нижних букв.
                row.add(new Key(A_SHIFT, "\u2191", "", 1f, null, null,
                        ICON_NONE, 0f));
            }
            row.addAll(letterRow(lang, lang.rows[r], shift));
            if (last) {
                // Как в 1.3 и в Gboard: backspace в конце буквенного ряда,
                // справа под большим пальцем. На символах и эмодзи он стоит
                // в том же месте — в конце последнего ряда содержимого.
                row.add(backspace());
            }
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
            String[] variants = variants(lang, c);
            String longLabel = null;
            String longOutput = null;
            String[] altLabels = new String[0];
            String[] altOutputs = new String[0];
            if (variants.length > 0) {
                List<String> labels = new ArrayList<>(variants.length);
                List<String> outputs = new ArrayList<>(variants.length);
                for (String variant : variants) {
                    String value = shift
                            ? variant.toUpperCase(Locale.ROOT) : variant;
                    if (value.isEmpty() || value.equals(label)) continue;
                    labels.add(value);
                    outputs.add(value);
                }
                altLabels = labels.toArray(new String[0]);
                altOutputs = outputs.toArray(new String[0]);
                if (altLabels.length > 0) {
                    longLabel = altLabels[0];
                    longOutput = altOutputs[0];
                }
            }
            row.add(new Key(A_CHAR, label, label, 1f,
                    longLabel, longOutput, ICON_NONE, 0f, 0, 0, 0,
                    altLabels, altOutputs));
        }
        return row;
    }

    /**
     * Нижний ряд одинаков на всех страницах: переключатель страницы, язык,
     * запятая, пробел, точка и Enter. Backspace сюда не входит — он всегда
     * стоит в конце последнего ряда содержимого и поэтому не двигается.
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
        row.add(new Key(A_ENTER, label(enterLabel, "\u2192"), "",
                1.0f, null, null, ICON_NONE, 48f));
        return row;
    }

    private static Key backspace() {
        return new Key(A_BACKSPACE, "\u2190", "", 1f, null, null,
                ICON_NONE, 0f);
    }

    /**
     * Backspace для сетки из десяти мест: ширина задаётся весом, а не
     * фиксированными dp. Так ряд не меняет масштаб остальных клавиш.
     */
    private static Key symbolBackspace(float weight) {
        return new Key(A_BACKSPACE, "\u2190", "", weight, null, null,
                ICON_NONE);
    }

    private static List<List<Key>> customRows(Custom custom, boolean shift,
                                               boolean numberRow, String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (numberRow && custom.autoFill) rows.add(digits(shift));

        for (List<Key> source : custom.rows) {
            List<Key> row = new ArrayList<>();
            for (Key key : source) row.add(shift ? shifted(key) : key);
            rows.add(row);
        }

        if (!custom.autoFill) return rows;

        boolean shiftKey = false;
        for (List<Key> row : rows) {
            for (Key key : row) {
                if (key.action == A_SHIFT) shiftKey = true;
            }
        }
        if (custom.shift && !shiftKey && !rows.isEmpty()) {
            rows.get(rows.size() - 1).add(0,
                    new Key(A_SHIFT, "\u2191", "", 1f, null, null,
                            ICON_NONE, 0f));
        }
        if (!usesOwnBottom(custom)) {
            if (!hasAction(custom, A_BACKSPACE) && !rows.isEmpty()) {
                rows.get(rows.size() - 1).add(backspace());
            }
            rows.add(bottomRow(PAGE_LETTERS, shortName(custom.id), enterLabel));
        }
        return rows;
    }

    /** Страница, сохранённая пользователем: без автоматических добавок. */
    private static List<List<Key>> customPageRows(Custom custom, int page,
                                                   List<List<Key>> source,
                                                   boolean shift, boolean numberRow,
                                                   String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (custom.autoFill && numberRow) rows.add(digits(shift));
        for (List<Key> sourceRow : source) {
            List<Key> row = new ArrayList<>();
            for (Key key : sourceRow) row.add(shift ? shifted(key) : key);
            rows.add(row);
        }
        if (!custom.autoFill) return rows;

        if (!hasActionRows(rows, A_BACKSPACE) && !rows.isEmpty()) {
            rows.get(rows.size() - 1).add(backspace());
        }
        if (!hasActionRows(rows, A_SPACE) || !hasActionRows(rows, A_ENTER)) {
            rows.add(bottomRow(page, shortName(custom.id), enterLabel));
        }
        return rows;
    }

    private static boolean hasAction(Custom custom, int action) {
        for (List<Key> row : custom.rows) {
            for (Key key : row) {
                if (key.action == action) return true;
            }
        }
        return false;
    }

    private static boolean hasActionRows(List<List<Key>> rows, int action) {
        for (List<Key> row : rows) {
            for (Key key : row) {
                if (key.action == action) return true;
            }
        }
        return false;
    }

    /**
     * Страница по умолчанию с заданным общим числом рядов, включая нижний.
     * Нужна редактору: каждая страница создаётся сразу такой же высоты.
     */
    static List<List<Key>> defaultPage(int page, int totalRows,
                                       String langShort, String enterLabel,
                                       List<String> emojiRecent) {
        int content = Math.max(1, totalRows - 1);
        if (page == PAGE_SYMBOLS) return symbols(content, langShort, enterLabel);
        if (page == PAGE_SYMBOLS2) return symbols2(content, langShort, enterLabel);
        if (page == PAGE_EMOJI) {
            return emoji(content, langShort, enterLabel, emojiRecent);
        }
        Lang l = LANGS.get("ru");
        return letters(l, false, false, enterLabel);
    }

    private static Key shifted(Key key) {
        if (key.action != A_CHAR || key.label.isEmpty()) return key;
        String label = key.label.toUpperCase(Locale.ROOT);
        String output = key.output.toUpperCase(Locale.ROOT);
        String longLabel = key.longLabel == null
                ? null : key.longLabel.toUpperCase(Locale.ROOT);
        String longOutput = key.longOutput == null
                ? null : key.longOutput.toUpperCase(Locale.ROOT);
        String[] altLabels = upper(key.altLabels);
        String[] alts = upper(key.alts);
        return new Key(key.action, label, output, key.weight,
                longLabel, longOutput, key.icon, key.fixed,
                key.fillColor, key.textColor, key.textSize,
                altLabels, alts);
    }

    private static String[] upper(String[] values) {
        if (values == null) return new String[0];
        String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = values[i] == null
                    ? null : values[i].toUpperCase(Locale.ROOT);
        }
        return out;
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

    /**
     * Первая страница символов — как в HeliBoard/Gboard: цифры, верхний ряд
     * знаков (в долгом нажатии цифр или отдельным рядом, если есть место),
     * общий ряд @ # … и последний ряд с эмодзи, #+= и backspace.
     */
    private static List<List<Key>> symbols(int contentRows, String langShort,
                                           String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (contentRows <= 1) {
            rows.add(symbolLastRow());
            rows.add(bottomRow(PAGE_SYMBOLS, langShort, enterLabel));
            return rows;
        }

        if (contentRows >= 2) {
            rows.add(contentRows >= 4 ? plainDigits() : symbolDigits());
        }
        if (contentRows >= 4) rows.add(symbolTopRow());
        if (contentRows >= 3) rows.add(symbolSecondRow());

        int core = contentRows >= 4 ? 4 : Math.min(contentRows, 3);
        for (int i = 0; i < contentRows - core; i++) {
            rows.add(extraSymbolRow(i));
        }
        rows.add(symbolLastRow());
        rows.add(bottomRow(PAGE_SYMBOLS, langShort, enterLabel));
        return rows;
    }

    /**
     * Вторая страница символов — как страница =\&lt; в Gboard: математика,
     * валюты, типографика, скобки и стрелки. Эмодзи живёт в ряду содержимого,
     * а не в нижнем ряду; 123 и backspace всегда в последнем ряду.
     */
    private static List<List<Key>> symbols2(int contentRows, String langShort,
                                            String enterLabel) {
        List<List<Key>> rows = new ArrayList<>();
        if (contentRows <= 2) {
            rows.add(contentRows >= 2 ? symbolTopRow2() : symbolShortRow2());
            if (contentRows >= 2) rows.add(symbolShortRow2());
            rows.add(bottomRow(PAGE_SYMBOLS2, langShort, enterLabel));
            return rows;
        }

        rows.add(symbolTopRow2());
        rows.add(symbolSecondRow2());
        if (contentRows >= 4) rows.add(symbolThirdRow2());
        for (int i = 0; i < contentRows - 4; i++) {
            rows.add(extraSymbolRow(i + 1));
        }
        rows.add(contentRows >= 4 ? symbolLastRow2() : symbolShortRow2());
        rows.add(bottomRow(PAGE_SYMBOLS2, langShort, enterLabel));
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

    /** Цифры отдельного числового ряда: дроби и степени, как в HeliBoard. */
    private static List<Key> plainDigits() {
        String[][] alt = {
                {"¹", "½", "⅓", "¼", "⅛"},
                {"²", "⅔"},
                {"³", "¾", "⅜"},
                {"⁴"},
                {"⁵", "⅝"},
                {"⁶"},
                {"⁷", "⅞"},
                {"⁸"},
                {"⁹"},
                {"⁰", "ⁿ", "∅"}
        };
        List<Key> row = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String d = String.valueOf((i + 1) % 10);
            String first = alt[i][0];
            row.add(new Key(A_CHAR, d, d, 1f, first, first, ICON_NONE,
                    0f, 0, 0, 0, alt[i], alt[i]));
        }
        return row;
    }

    /** Верхний ряд symbols.txt: виден, когда на странице есть место. */
    private static List<Key> symbolTopRow() {
        return keyRow(
                sym("%", "‰"),
                sym("\\", "|"),
                sym("|", "\\"),
                sym("=", "≠", "≈", "∞"),
                sym("[", "{"),
                sym("]", "}"),
                sym("<", "‹", "≤", "«"),
                sym(">", "›", "≥", "»"),
                sym("{", "["),
                sym("}", "]"));
    }

    /** Второй ряд symbols.txt: @ # валюта _ & - + ( ) / . */
    private static List<Key> symbolSecondRow() {
        return keyRow(
                sym("@", "©"),
                sym("#", "№"),
                sym("₽", "€", "$", "£", "¥", "₱", "¢"),
                sym("_", "%", "‰"),
                sym("&", "§"),
                sym("-", "–", "⁻", "—", "·"),
                sym("+", "±", "⁺"),
                sym("(", "⁽", "<", "{", "["),
                sym(")", "⁾", ">", "}", "]"),
                sym("/"));
    }

    /**
     * Последний ряд первой страницы: 8 знаков + #+= + backspace.
     * Backspace занимает два места из десяти, поэтому все знаки стоят
     * в тех же колонках, что и в рядах выше, а сам он не «прыгает».
     */
    private static List<Key> symbolLastRow() {
        List<Key> row = new ArrayList<>();
        row.add(new Key(A_SYMBOLS2, "#+=", "", 1.0f,
                null, null, ICON_NONE));
        row.add(sym("*", "†", "‡", "★"));
        row.add(sym("\"", "„", "“", "”", "«", "»"));
        row.add(sym("'", "‚", "‘", "’", "‹", "›"));
        row.add(sym(":", "…"));
        row.add(sym(";", "·"));
        row.add(sym("!", "¡"));
        row.add(sym("?", "¿"));
        row.add(symbolBackspace(2.0f));
        return row;
    }

    /** Первый ряд страницы =\&lt;: тильда, обратный слэш, точка и математика. */
    private static List<Key> symbolTopRow2() {
        return keyRow(
                sym("~", "`"),
                sym("`", "~"),
                sym("|", "\\", "¦"),
                sym("•", "♪", "♥", "♠", "♦", "♣"),
                sym("√"),
                sym("π", "Π"),
                sym("÷"),
                sym("×"),
                sym("¶", "§"),
                sym("∆", "Δ"));
    }

    /** Второй ряд страницы =\&lt;: валюты, степень и математика. */
    private static List<Key> symbolSecondRow2() {
        return keyRow(
                sym("$", "£", "¢", "€", "¥", "₱", "₽"),
                sym("€", "£", "¥", "$", "¢", "₱", "₽"),
                sym("£", "€", "¥", "$", "¢", "₱", "₽"),
                sym("¥", "₩", "$", "€", "£", "₽"),
                sym("^", "↑", "↓", "←", "→"),
                sym("°", "′", "″"),
                sym("=", "≠", "⁼", "≈", "∞"),
                sym("≠", "=", "⁼", "≈", "∞"),
                sym("{", "["),
                sym("}", "]"));
    }

    /** Третий ряд страницы =\&lt;: типографика и скобки. */
    private static List<Key> symbolThirdRow2() {
        return keyRow(
                sym("©", "℗"),
                sym("®", "℠"),
                sym("™", "✓"),
                sym("%", "℅", "‰"),
                sym("\\", "|"),
                sym("[", "{"),
                sym("]", "}"),
                sym("<", "‹", "≤", "«"),
                sym(">", "›", "≥", "»"),
                sym("&", "§"));
    }

    /**
     * Короткий последний ряд: 123, типографика, скобки и backspace.
     * 123 стоит первым, как #+= на первой странице, — переключатель
     * страниц не перескакивает с края на край.
     */
    private static List<Key> symbolShortRow2() {
        return keyRow(
                new Key(A_SYMBOLS1, "123", "", 1.0f,
                        null, null, ICON_NONE),
                sym("©", "℗"),
                sym("®", "℠"),
                sym("™", "✓"),
                sym("%", "℅", "‰"),
                sym("[", "{"),
                sym("]", "}"),
                sym("<", "‹", "≤", "«"),
                sym(">", "›", "≥", "»"),
                symbolBackspace(1.0f));
    }

    /** Последний ряд страницы =\&lt;: 123, стрелки, сравнения и backspace. */
    private static List<Key> symbolLastRow2() {
        return keyRow(
                new Key(A_SYMBOLS1, "123", "", 1.0f,
                        null, null, ICON_NONE),
                sym("↑", "⇧", "⇑"),
                sym("↓", "⇩"),
                sym("←", "⇐"),
                sym("→", "⇒"),
                sym("‹", "≤", "«", "<"),
                sym("›", "≥", "»", ">"),
                sym("≤", "<", "‹"),
                sym("≥", ">", "›"),
                symbolBackspace(1.0f));
    }

    private static List<Key> keyRow(Key... keys) {
        List<Key> row = new ArrayList<>();
        for (Key key : keys) row.add(key);
        return row;
    }

    /** Клавиша со всеми вариантами долгого нажатия. */
    private static Key sym(String label, String... alts) {
        String[] labels = alts == null ? new String[0] : alts;
        String first = labels.length == 0 ? null : labels[0];
        return new Key(A_CHAR, label, label, 1f, first, first, ICON_NONE,
                0f, 0, 0, 0, labels, labels);
    }

    private static List<Key> symRow(String[] labels) {
        List<Key> row = new ArrayList<>();
        for (String label : labels) {
            row.add(new Key(A_CHAR, label, label, 1f, null, null, ICON_NONE));
        }
        return row;
    }

    private static List<Key> extraSymbolRow(int index) {
        int i = Math.floorMod(index, EXTRA_SYMBOL_ROWS.length);
        return symRow(EXTRA_SYMBOL_ROWS[i]);
    }

    private static final String[][] EXTRA_SYMBOL_ROWS = {
            {"↑", "↓", "←", "→", "‹", "›", "≤", "≥", "«", "»"},
            {"–", "—", "·", "±", "⁺", "⁻", "⁽", "⁾", "℅", "‰"},
            {"¢", "₱", "₩", "₪", "₫", "₴", "₦", "₡", "₭", "₲"},
            {"′", "″", "§", "℗", "℠", "№", "☆", "★", "○", "●"},
            {"≠", "≈", "∞", "⁼", "≡", "∆", "Δ", "π", "Π", "√"},
            {"♥", "♠", "♦", "♣", "♪", "♫", "¶", "©", "®", "™"}
    };

    private static List<List<Key>> emoji(int contentRows, String langShort,
                                         String enterLabel, List<String> recent) {
        List<List<Key>> rows = new ArrayList<>();
        List<String> pool = new ArrayList<>();
        if (recent != null) {
            for (String e : recent) {
                if (e != null && !e.isEmpty() && !pool.contains(e)) pool.add(e);
            }
        }
        for (String e : EMOJI) {
            if (!pool.contains(e)) pool.add(e);
        }
        // Десять мест в ряду, как у символов: ширина клавиш совпадает.
        int slots = 10;
        int index = 0;
        for (int r = 0; r < contentRows; r++) {
            List<Key> row = new ArrayList<>();
            int count = slots - (r == contentRows - 1 ? 1 : 0);
            for (int c = 0; c < count; c++) {
                String e = pool.get(index % pool.size());
                index++;
                row.add(new Key(A_CHAR, e, e, 1f, null, null, ICON_NONE));
            }
            if (r == contentRows - 1) row.add(symbolBackspace(1.0f));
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
