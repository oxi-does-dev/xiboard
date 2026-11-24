package ru.oxi.xiboard;

/** Палитры и акценты. */
final class Theme {

    static final String[] NAMES = {"Уголь", "Полночь", "Бумага", "Лес"};
    static final String[] ACCENT_NAMES = {"лайм", "синий", "янтарь",
            "розовый", "алый", "бирюза"};

    private static final int[] ACCENTS = {
            0xFF7ED957, 0xFF6EA8FF, 0xFFFFB454,
            0xFFFF7A9C, 0xFFFF6B5E, 0xFF5EE0D0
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
    final boolean light;

    private Theme(int bg, int key, int keyPressed, int special, int specialPressed,
                  int border, int text, int muted, int strip,
                  int accent, boolean light) {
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
        this.onAccent = contrast(accent);
        this.light = light;
    }

    static Theme of(int palette, int accentIndex) {
        int accent = ACCENTS[Prefs.clamp(accentIndex, 0, ACCENTS.length - 1)];
        switch (Prefs.clamp(palette, 0, NAMES.length - 1)) {
            case 1:
                return new Theme(0xFF060A12, 0xFF111A2C, 0xFF1E2C48,
                        0xFF18233A, 0xFF263759, 0xFF24314F,
                        0xFFE8EEFF, 0xFF8FA0C4, 0xFF0A111F, accent, false);
            case 2:
                return new Theme(0xFFF4EFE3, 0xFFFFFFFF, 0xFFE5DDCB,
                        0xFFE9E2D3, 0xFFD9CFBA, 0xFFD8CEB9,
                        0xFF24211B, 0xFF7A7365, 0xFFEDE6D7, accent, true);
            case 3:
                return new Theme(0xFF050D08, 0xFF0E1B13, 0xFF1B2E20,
                        0xFF14251A, 0xFF223A2A, 0xFF213A29,
                        0xFFEAF5EC, 0xFF8FA998, 0xFF08130C, accent, false);
            default:
                return new Theme(0xFF000000, 0xFF121212, 0xFF2B2B2B,
                        0xFF1A1A1A, 0xFF303030, 0xFF2C2C2C,
                        0xFFF4F1E8, 0xFF9B958A, 0xFF090909, accent, false);
        }
    }

    static int accentColor(int index) {
        return ACCENTS[Prefs.clamp(index, 0, ACCENTS.length - 1)];
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    /** Чёрный или белый текст поверх цвета. */
    static int contrast(int color) {
        double r = ((color >> 16) & 0xFF) / 255.0;
        double g = ((color >> 8) & 0xFF) / 255.0;
        double b = (color & 0xFF) / 255.0;
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return lum > 0.55 ? 0xFF101010 : 0xFFFFFFFF;
    }
}
