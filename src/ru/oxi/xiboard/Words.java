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
                List<String> lines = new ArrayList<>(65000);
                read("ru_words.txt", lines);
                read("en_words.txt", lines);
                read("el_words.txt", lines);
                list.load(lines);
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

    String correct(String word) {
        if (!ready) return null;
        synchronized (user) {
            return list.correct(word, user);
        }
    }

    boolean known(String word) {
        return ready && list.isKnown(word);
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
        if (list.isKnown(w)) return;
        int n = WordStore.learn(ctx, w);
        if (n <= 0) return;
        synchronized (user) {
            user.put(w, n);
        }
    }
}
