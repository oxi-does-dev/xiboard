package ru.oxi.xiboard;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Палитры и акценты. Набор тем повторяет OpenSchool: бумага, тёмная
 * бумага, Full black, Nord, Catppuccin, Gruvbox и следование системе.
 */
final class Theme {

    static final int AUTO = 0;
    static final int LIGHT = 1;
    static final int DARK = 2;
    static final int BLACK = 3;
    static final int NORD = 4;
    static final int CATPPUCCIN = 5;
    static final int GRUVBOX = 6;
    static final int DEFAULT = NORD; // OxiEcosystem default

    static final String[] NAMES = {
            "Как в системе", "Светлая бумага", "Тёмная бумага",
            "Full black", "Nord", "Catppuccin", "Gruvbox"
    };

    /** 0 — акцент темы, дальше — цвета OpenSchool. */
    static final String[] ACCENT_NAMES = {
            "тема", "белый", "голубой", "лиловый", "зелёный", "янтарный",
            "красный", "бирюзовый", "синий", "фиолетовый", "розовый"
    };

    private static final int[] ACCENTS = {
            0,
            0xFFFFFFFF, 0xFF8FB0D4, 0xFFB79BC4, 0xFF85B394,
            0xFFD6A960, 0xFFD9827A, 0xFF7FB8B8, 0xFF89B4FA,
            0xFFCBA6F7, 0xFFF5C2E7
    };

    final int bg;
    final int key;
    final int keyPressed;
    final int special;
    final int specialPressed;
    final int border;
    final int text;
    final int muted;
    final int strip;
    final int accent;
    final int onAccent;
    final int green;
    final int amber;
    final int red;
    final boolean light;
    /** Full black: акцент рисуется белым контуром, а не заливкой. */
    final boolean outlineAccent;

    private Theme(int bg, int key, int keyPressed, int special, int specialPressed,
                  int border, int text, int muted, int strip, int accent,
                  int green, int amber, int red, boolean light,
                  boolean outlineAccent) {
        this.bg = bg;
        this.key = key;
        this.keyPressed = keyPressed;
        this.special = special;
        this.specialPressed = specialPressed;
        this.border = border;
        this.text = text;
        this.muted = muted;
        this.strip = strip;
        this.accent = accent;
        this.onAccent = outlineAccent ? text : inkOn(accent);
        this.green = green;
        this.amber = amber;
        this.red = red;
        this.light = light;
        this.outlineAccent = outlineAccent;
    }

    static int resolve(int mode, boolean night) {
        if (mode == AUTO) return night ? NORD : LIGHT; // OxiEcosystem
        return clamp(mode, LIGHT, GRUVBOX);
    }

    static boolean night(Context c) {
        int mode = c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    static Theme of(int mode, int accentIndex, boolean night) {
        return build(resolve(mode, night), accentIndex);
    }

    /** Для мест, где режим уже разрешён: чёрная тема по умолчанию. */
    static Theme of(int mode, int accentIndex) {
        return build(resolve(mode, false), accentIndex);
    }

    /**
     * Переопределения цветов: -1 — оставить как в палитре.
     * Порядок: фон, клавиша, нажатая, служебная, нажатая служебная,
     * рамка, текст, вторичный текст, полоса, акцент.
     */
    static Theme withOverrides(Theme base, int[] overrides) {
        if (base == null || overrides == null
                || overrides.length < 13) return base;
        boolean any = false;
        for (int v : overrides) {
            if (v != -1) {
                any = true;
                break;
            }
        }
        if (!any) return base;
        int bg = pick(overrides[0], base.bg);
        int key = pick(overrides[1], base.key);
        int keyPressed = pick(overrides[2], base.keyPressed);
        int special = pick(overrides[3], base.special);
        int specialPressed = pick(overrides[4], base.specialPressed);
        int border = pick(overrides[5], base.border);
        int text = pick(overrides[6], base.text);
        int muted = pick(overrides[7], base.muted);
        int strip = pick(overrides[8], base.strip);
        int accent = pick(overrides[9], base.accent);
        int green = pick(overrides[10], base.green);
        int amber = pick(overrides[11], base.amber);
        int red = pick(overrides[12], base.red);
        boolean outline = base.outlineAccent && overrides[9] == -1;
        return new Theme(bg, key, keyPressed, special, specialPressed,
                border, text, muted, strip, accent, green,
                amber, red, base.light, outline);
    }

    private static int pick(int value, int fallback) {
        return value == -1 ? fallback : value;
    }

    int signature() {
        return java.util.Arrays.hashCode(new int[]{
                bg, key, keyPressed, special, specialPressed, border,
                text, muted, strip, accent, onAccent, green, amber, red,
                light ? 1 : 0, outlineAccent ? 1 : 0
        });
    }

    private static Theme build(int palette, int accentIndex) {
        int bg, key, keyPressed, special, specialPressed, border, text, muted;
        int strip, themeAccent, green, amber, red;
        boolean light;
        boolean outline = false;

        switch (palette) {
            case LIGHT:
                bg = 0xFFF5EFE2;
                key = 0xFFFFFCF4;
                keyPressed = 0xFFFFF8E6;
                special = 0xFFEDE5D3;
                specialPressed = 0xFFD9CEB8;
                border = 0xFFD3C7AE;
                text = 0xFF2B2A26;
                muted = 0xFF7A7365;
                strip = 0xFFEDE5D3;
                themeAccent = 0xFF34577D;
                green = 0xFF2F6B4F;
                amber = 0xFF9A6A22;
                red = 0xFFB0403A;
                light = true;
                break;
            case DARK:
                bg = 0xFF171613;
                key = 0xFF201E1A;
                keyPressed = 0xFF2C2A20;
                special = 0xFF2A2721;
                specialPressed = 0xFF35312A;
                border = 0xFF3E392F;
                text = 0xFFEAE3D5;
                muted = 0xFFA79D8B;
                strip = 0xFF201E1A;
                themeAccent = 0xFF8FB0D4;
                green = 0xFF85B394;
                amber = 0xFFD6A960;
                red = 0xFFD9827A;
                light = false;
                break;
            case NORD:
                bg = 0xFF2E3440;
                key = 0xFF3B4252;
                keyPressed = 0xFF434C5E;
                special = 0xFF434C5E;
                specialPressed = 0xFF4C566A;
                border = 0xFF4C566A;
                text = 0xFFECEFF4;
                muted = 0xFFAEB8C8;
                strip = 0xFF3B4252;
                themeAccent = 0xFF88C0D0;
                green = 0xFFA3BE8C;
                amber = 0xFFEBCB8B;
                red = 0xFFBF616A;
                light = false;
                break;
            case CATPPUCCIN:
                bg = 0xFF1E1E2E;
                key = 0xFF181825;
                keyPressed = 0xFF313244;
                special = 0xFF313244;
                specialPressed = 0xFF45475A;
                border = 0xFF45475A;
                text = 0xFFCDD6F4;
                muted = 0xFFA6ADC8;
                strip = 0xFF181825;
                themeAccent = 0xFF89B4FA;
                green = 0xFFA6E3A1;
                amber = 0xFFF9E2AF;
                red = 0xFFF38BA8;
                light = false;
                break;
            case GRUVBOX:
                bg = 0xFF282828;
                key = 0xFF32302F;
                keyPressed = 0xFF3C3836;
                special = 0xFF3C3836;
                specialPressed = 0xFF504945;
                border = 0xFF504945;
                text = 0xFFEBDBB2;
                muted = 0xFFA89984;
                strip = 0xFF32302F;
                themeAccent = 0xFF83A598;
                green = 0xFFB8BB26;
                amber = 0xFFFABD2F;
                red = 0xFFFB4934;
                light = false;
                break;
            case BLACK:
            default:
                bg = 0xFF000000;
                key = 0xFF050505;
                keyPressed = 0xFF0A0A0A;
                special = 0xFF0D0D0D;
                specialPressed = 0xFF262626;
                border = 0xFFFFFFFF;
                text = 0xFFFFFFFF;
                muted = 0xFF9C9C9C;
                strip = 0xFF050505;
                themeAccent = 0xFFFFFFFF;
                green = 0xFF7FC58F;
                amber = 0xFFE0B45C;
                red = 0xFFE58C84;
                light = false;
                outline = true;
                break;
        }

        int accent = ACCENTS[clamp(accentIndex, 0, ACCENTS.length - 1)];
        if (accent == 0) accent = themeAccent;
        outline = outline && accentIndex == 0;
        return new Theme(bg, key, keyPressed, special, specialPressed,
                border, text, muted, strip, accent, green, amber, red,
                light, outline);
    }

    /** Заливка акцентной кнопки: в Full black это фон, а не белая плашка. */
    int accentFill() {
        return outlineAccent ? bg : accent;
    }

    int accentText() {
        return outlineAccent ? text : onAccent;
    }

    int accentStroke() {
        return outlineAccent ? accent : 0;
    }

    static int accentColor(int index, int fallback) {
        int c = ACCENTS[clamp(index, 0, ACCENTS.length - 1)];
        return c == 0 ? fallback : c;
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    /** Чёрный или белый текст поверх цвета. */
    static int contrast(int color) {
        return inkOn(color);
    }

    /** Как в OpenSchool: порог 0.179, ниже — белый текст. */
    private static int inkOn(int color) {
        double r = linearChannel((color >> 16) & 0xFF);
        double g = linearChannel((color >> 8) & 0xFF);
        double b = linearChannel(color & 0xFF);
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return lum > 0.179 ? 0xFF000000 : 0xFFFFFFFF;
    }

    private static double linearChannel(int v) {
        double c = v / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
