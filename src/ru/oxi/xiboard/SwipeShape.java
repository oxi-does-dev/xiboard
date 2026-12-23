package ru.oxi.xiboard;

import java.util.Map;

/**
 * Геометрия свайпа: насколько проведённая пальцем линия похожа на слово.
 * Слово превращается в ломаную через центры его клавиш, оба пути
 * пересэмплируются в одинаковое число точек, и считается среднее
 * расстояние в размерах клавиши. Без Android — проверяется тестами.
 *
 * <p>Без геометрии слова вроде «дела» и «детка» неразличимы: палец по
 * пути д→е→л→а проходит и через «т», и через «к», а частотный вес
 * вытаскивает «детка» вперёд.</p>
 */
final class SwipeShape {

    private static final int POINTS = 24;

    private SwipeShape() {
    }

    /**
     * @param word    слово-кандидат
     * @param xs,ys   точки реального пути в координатах клавиатуры
     * @param centers центр каждой буквы на текущей раскладке
     * @param key     высота клавиши в тех же координатах
     * @return среднее расстояние в клавишах; 99 — буквы нет на раскладке
     */
    static float distance(String word, float[] xs, float[] ys,
                          Map<Character, float[]> centers, float key) {
        if (word == null || word.isEmpty() || xs == null || ys == null
                || centers == null || key <= 0f) {
            return 99f;
        }
        if (xs.length < 2 || ys.length < 2 || xs.length != ys.length) return 99f;

        int n = word.length();
        float[] ix = new float[n];
        float[] iy = new float[n];
        int m = 0;
        for (int i = 0; i < n; i++) {
            char c = WordUtil.fold(String.valueOf(word.charAt(i))).charAt(0);
            float[] p = centers.get(c);
            if (p == null) return 99f;
            // Повторная буква подряд — та же клавиша, точку не добавляем.
            if (m > 0 && ix[m - 1] == p[0] && iy[m - 1] == p[1]) continue;
            ix[m] = p[0];
            iy[m] = p[1];
            m++;
        }
        if (m < 2) return 99f;

        float[] ax = new float[POINTS];
        float[] ay = new float[POINTS];
        float[] bx = new float[POINTS];
        float[] by = new float[POINTS];
        if (!resample(xs, ys, ax, ay) || !resample(ix, iy, m, bx, by)) {
            return 99f;
        }

        float sum = 0f;
        float cover = 0f;
        for (int i = 0; i < POINTS; i++) {
            sum += (float) Math.hypot(ax[i] - bx[i], ay[i] - by[i]);
            cover += (float) Math.hypot(
                    ax[i] - nearestX(bx, by, m, ax[i], ay[i]),
                    ay[i] - nearestY(bx, by, m, ax[i], ay[i]));
        }
        float average = sum / POINTS / key;
        // Путь не должен «висеть» в стороне от слова: иначе короткое
        // слово, случайно совпавшее с частью жеста, обыграет длинное.
        cover = cover / POINTS / key;

        // Концы важнее середины: жест начинается и заканчивается на
        // конкретных клавишах. Если палец остановился далеко от
        // последней буквы слова, это почти наверняка другое слово.
        float end = (float) Math.hypot(xs[xs.length - 1] - ix[m - 1],
                ys[ys.length - 1] - iy[m - 1]) / key;
        float start = (float) Math.hypot(xs[0] - ix[0], ys[0] - iy[0]) / key;
        return average + cover * 0.45f + end * 0.35f + start * 0.15f;
    }

    /**
     * Ближайшая точка на ломаной слова. Храним её в двух временных
     * полях, чтобы не создавать объекты на каждый вызов: жестов
     * немного, но слов-кандидатов сотни.
     */
    private static float nearX;
    private static float nearY;

    private static float nearestX(float[] xs, float[] ys, int n,
                                  float px, float py) {
        nearest(xs, ys, n, px, py);
        return nearX;
    }

    private static float nearestY(float[] xs, float[] ys, int n,
                                  float px, float py) {
        nearest(xs, ys, n, px, py);
        return nearY;
    }

    private static void nearest(float[] xs, float[] ys, int n,
                                float px, float py) {
        float best = Float.MAX_VALUE;
        nearX = xs[0];
        nearY = ys[0];
        for (int i = 0; i + 1 < n; i++) {
            float dx = xs[i + 1] - xs[i];
            float dy = ys[i + 1] - ys[i];
            float len = dx * dx + dy * dy;
            float t = 0f;
            if (len > 0.0001f) {
                t = ((px - xs[i]) * dx + (py - ys[i]) * dy) / len;
                if (t < 0f) t = 0f;
                if (t > 1f) t = 1f;
            }
            float qx = xs[i] + dx * t;
            float qy = ys[i] + dy * t;
            float d = (px - qx) * (px - qx) + (py - qy) * (py - qy);
            if (d < best) {
                best = d;
                nearX = qx;
                nearY = qy;
            }
        }
    }

    private static boolean resample(float[] xs, float[] ys,
                                   float[] outX, float[] outY) {
        return resample(xs, ys, xs.length, outX, outY);
    }

    /** Разложить ломаную в POINTS точек на равных долях длины. */
    private static boolean resample(float[] xs, float[] ys, int n,
                                   float[] outX, float[] outY) {
        if (n < 2) return false;
        float[] cum = new float[n];
        for (int i = 1; i < n; i++) {
            cum[i] = cum[i - 1] + (float) Math.hypot(
                    xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        }
        float total = cum[n - 1];
        if (total <= 0.0001f) return false;
        int seg = 0;
        for (int p = 0; p < POINTS; p++) {
            float target = total * p / (POINTS - 1f);
            while (seg < n - 2 && cum[seg + 1] < target) seg++;
            float span = cum[seg + 1] - cum[seg];
            float t = span <= 0.0001f ? 0f : (target - cum[seg]) / span;
            if (t < 0f) t = 0f;
            if (t > 1f) t = 1f;
            outX[p] = xs[seg] + (xs[seg + 1] - xs[seg]) * t;
            outY[p] = ys[seg] + (ys[seg + 1] - ys[seg]) * t;
        }
        return true;
    }
}
