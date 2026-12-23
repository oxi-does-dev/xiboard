package ru.oxi.xiboard;

import android.content.Context;
import android.graphics.Typeface;

/**
 * Цветной шрифт Noto Emoji из assets. Системный шрифт на части устройств
 * не знает эмодзи Unicode 17–18, поэтому для панели и клавиш используем
 * собственный, чтобы новые эмодзи не превращались в квадраты.
 */
final class EmojiFont {

    private static Typeface cached;

    private EmojiFont() {
    }

    static synchronized Typeface get(Context context) {
        if (cached == null) {
            try {
                cached = Typeface.createFromAsset(context.getAssets(),
                        "emoji/NotoColorEmoji.ttf");
            } catch (Throwable error) {
                // Битый или слишком тяжёлый шрифт не должен ронять клавиатуру:
                // новые знаки просто останутся системными.
                CrashLog.write(context, error);
                cached = Typeface.DEFAULT;
            }
        }
        return cached;
    }
}
