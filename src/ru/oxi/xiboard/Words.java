package ru.oxi.xiboard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Встроенный словарь и личные слова. Загрузка в фоне. */
final class Words {

    private final Context ctx;
    private final WordList list = new WordList();
    private final Map<String, Integer> user = new HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    private CountryNames countriesEn;
    private CountryNames countriesRu;

    private volatile boolean ready;
    private volatile boolean started;

    Words(Context context) {
        this.ctx = context.getApplicationContext();
    }

    boolean isReady() {
        return ready;
    }

    void loadAsync(final Runnable done) {
        if (started) return;
        started = true;
        new Thread(new Runnable() {
            @Override public void run() {
                List<String> lines = new ArrayList<>(360000);
                read("ru_words.txt", lines);
                read("ru_extra.txt", lines);
                read("en_words.txt", lines);
                read("el_words.txt", lines);
                final DictBloom bloomRu = loadBloom("known_ru.bin");
                final DictBloom bloomEn = loadBloom("known_en.bin");
                list.setKnownWords(new WordList.KnownWords() {
                    @Override public boolean contains(String folded) {
                        if (WordUtil.isCyrillic(folded)) {
                            return bloomRu != null && bloomRu.contains(folded);
                        }
                        if (WordUtil.isAsciiWord(folded)) {
                            return bloomEn != null && bloomEn.contains(folded);
                        }
                        return false;
                    }
                });
                list.load(lines);
                countriesEn = CountryNames.load(ctx, "countries_en.txt");
                countriesRu = CountryNames.load(ctx, "countries_ru.txt");
                synchronized (user) {
                    user.clear();
                    user.putAll(WordStore.all(ctx));
                }
                ready = true;
                if (done != null) main.post(done);
            }
        }, "xiboard-dict").start();
    }

    private void read(String asset, List<String> out) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open(asset), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty()) out.add(line);
            }
        } catch (Exception ignored) {
            // без словаря клавиатура всё равно печатает
        } finally {
            if (r != null) try { r.close(); } catch (Exception ignored) { }
        }
    }

    private DictBloom loadBloom(String asset) {
        java.io.InputStream in = null;
        try {
            in = ctx.getAssets().open(asset);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            byte[] bytes = out.toByteArray();
            return bytes.length == 0 ? null : new DictBloom(bytes);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
    }

    void reloadUser() {
        Map<String, Integer> fresh = WordStore.all(ctx);
        synchronized (user) {
            user.clear();
            user.putAll(fresh);
        }
    }

    List<String> suggest(String prefix, int limit) {
        if (!ready) return new ArrayList<>();
        synchronized (user) {
            return list.suggest(prefix, limit, user);
        }
    }

    List<String> swipe(String path, int limit) {
        if (!ready) return new ArrayList<>();
        synchronized (user) {
            return list.swipe(path, limit, user);
        }
    }

    /** Свайп с геометрией: точки пути и центры клавиш текущей раскладки. */
    List<String> swipe(String path, int limit, float[] xs, float[] ys,
                       java.util.Map<Character, float[]> centers,
                       float keySize) {
        if (!ready) return new ArrayList<>();
        synchronized (user) {
            return list.swipe(path, limit, user, xs, ys, centers, keySize);
        }
    }

    String correct(String word) {
        if (!ready) return null;
        synchronized (user) {
            return list.correct(word, user);
        }
    }

    boolean known(String word) {
        if (!ready) return false;
        String w = WordUtil.normalize(word);
        if (list.isKnown(w) || list.completeKnown(w)) return true;
        synchronized (user) {
            Integer n = user.get(w);
            return n != null && n >= 2;
        }
    }

    /** Страна/старое название перед курсором; null — не наше дело. */
    CountryNames.Fix countryFix(String before, String word, String dictLang) {
        if (!ready || word == null || word.isEmpty()) return null;
        CountryNames table;
        if ("ru".equals(dictLang)) table = countriesRu;
        else if ("en".equals(dictLang)) table = countriesEn;
        else return null;
        if (table == null) return null;
        return table.fix(before, word, known(word));
    }

    /** Запоминаем только то, чего нет во встроенном словаре. */
    void learn(String raw) {
        if (!ready) return;
        String w = WordUtil.normalize(raw);
        if (w.length() < 2 || !WordUtil.hasLetter(w)) return;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (!Character.isLetter(c) && c != '\'' && c != '-') return;
        }
        if (list.isKnown(w) || list.completeKnown(w)) return;
        int n = WordStore.learn(ctx, w);
        if (n <= 0) return;
        synchronized (user) {
            user.put(w, n);
        }
    }
}
