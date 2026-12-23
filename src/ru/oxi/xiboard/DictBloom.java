package ru.oxi.xiboard;

/**
 * Компактный фильтр Блума с полным списком словоформ. Нужен, чтобы
 * автозамена не трогала настоящие слова, которых нет в частотном
 * словаре: редкие падежи, фамилии, формы глаголов. Фильтр даёт только
 * ответ «точно нет» или «скорее есть» (около 0,5 % ложных срабатываний),
 * поэтому он никогда не пропускает настоящее слово.
 *
 * Формат совпадает с tools/prepare-words.py: UTF-8, FNV-1a с двумя
 * разными seed, четыре бита на слово. Класс без Android, чтобы его
 * можно было проверять обычными JVM-тестами.
 */
final class DictBloom {

    private static final long BASIS_1 = 0xCBF29CE484222325L;
    private static final long BASIS_2 = 0x9E3779B97F4A7C15L;
    private static final long PRIME = 0x100000001B3L;
    private static final int HASHES = 4;

    private final byte[] bits;
    private final int bitCount;

    DictBloom(byte[] bits) {
        this.bits = bits == null ? new byte[0] : bits;
        this.bitCount = this.bits.length * 8;
    }

    boolean contains(String word) {
        if (word == null || word.isEmpty() || bits.length == 0) return false;
        long h1 = fnv(word, BASIS_1);
        long h2 = fnv(word, BASIS_2);
        for (int i = 0; i < HASHES; i++) {
            long x = (h1 + (long) i * h2) & 0x7FFFFFFFFFFFFFFFL;
            int index = (int) (x % bitCount);
            if ((bits[index >> 3] & (1 << (index & 7))) == 0) return false;
        }
        return true;
    }

    /** FNV-1a по UTF-8, как в Python-скрипте подготовки. */
    private static long fnv(String s, long basis) {
        long h = basis;
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i);
            if (c < 0x80) {
                h = step(h, c);
            } else if (c < 0x800) {
                h = step(h, 0xC0 | (c >> 6));
                h = step(h, 0x80 | (c & 0x3F));
            } else {
                h = step(h, 0xE0 | (c >> 12));
                h = step(h, 0x80 | ((c >> 6) & 0x3F));
                h = step(h, 0x80 | (c & 0x3F));
            }
        }
        return h;
    }

    private static long step(long h, int b) {
        h ^= (b & 0xFF);
        return h * PRIME;
    }
}
