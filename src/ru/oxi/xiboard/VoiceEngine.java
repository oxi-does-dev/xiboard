package ru.oxi.xiboard;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Офлайн-распознавание речи на Vosk. Лёгкая русская модель лежит в APK
 * и распаковывается при первом запуске. В настройках можно импортировать
 * более точную модель (zip с alphacephei.com/vosk/models): она хранится
 * в приватной папке приложения и используется вместо встроенной.
 */
final class VoiceEngine {

    interface Listener {
        void onStatus(String status);
        void onPartial(String text);
        /** Готовая фраза при непрерывной диктовке; слушание продолжается. */
        void onSegment(String text);
        void onResult(String text);
        void onError(String message);
    }

    /** Прогресс распаковки/импорта модели. */
    interface Progress {
        void onStatus(String status);
        boolean cancelled();
    }

    static final String ASSET = "vosk-model-small-ru-0.22.zip";
    static final String MODEL_NAME = "vosk-model-small-ru-0.22";
    private static final String STAMP = "ready-ru-small-0.22-1";
    private static final String CUSTOM_ROOT = "voice-model-big";
    private static final String CUSTOM_TMP = "voice-model-big.tmp";
    private static final int SAMPLE_RATE = 16000;

    /** Модель тяжёлая, поэтому держим её между сеансами. */
    private static Model sharedModel;
    private static String sharedModelPath;
    private static final Object MODEL_LOCK = new Object();

    private final Context context;
    private final Listener listener;
    private final boolean continuous;
    private volatile boolean stopped;
    private volatile AudioRecord record;
    private Thread thread;

    VoiceEngine(Context context, Listener listener) {
        this(context, listener, false);
    }

    VoiceEngine(Context context, Listener listener, boolean continuous) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.continuous = continuous;
    }

    /** Папка импортированной модели или null, если её нет. */
    static File customModelDir(Context context) {
        if (context == null) return null;
        return findModelDir(new File(context.getFilesDir(), CUSTOM_ROOT), 3);
    }

    static boolean hasCustomModel(Context context) {
        return customModelDir(context) != null;
    }

    static String activeModelName(Context context) {
        File custom = customModelDir(context);
        return custom == null ? MODEL_NAME : custom.getName();
    }

    /** Установить свою модель из zip. Старая модель заменяется только после успеха. */
    static File installCustomModel(Context context, InputStream raw,
                                   Progress progress) throws IOException {
        if (context == null || raw == null) throw new IOException("нет файла модели");
        File files = context.getFilesDir();
        File tmp = new File(files, CUSTOM_TMP);
        delete(tmp);
        if (!tmp.mkdirs()) throw new IOException("нет места для модели");
        boolean installed = false;
        try {
            if (progress != null) progress.onStatus("Распаковываю модель…");
            boolean done = extract(raw, tmp, progress);
            if (!done) throw new IOException("импорт отменён");
            if (findModelDir(tmp, 3) == null) {
                throw new IOException("в zip нет модели Vosk (нужны am/final.mdl и conf/model.conf)");
            }
            File root = new File(files, CUSTOM_ROOT);
            File old = new File(files, CUSTOM_ROOT + ".old");
            delete(old);
            if (root.exists() && !root.renameTo(old)) {
                throw new IOException("не удалось заменить модель");
            }
            if (!tmp.renameTo(root)) {
                if (old.exists()) old.renameTo(root);
                throw new IOException("не удалось установить модель");
            }
            installed = true;
            File found = findModelDir(root, 3);
            if (found == null) {
                delete(root);
                if (old.exists()) old.renameTo(root);
                throw new IOException("модель установлена, но не найдена");
            }
            delete(old);
            return found;
        } finally {
            if (!installed) delete(tmp);
        }
    }

    static void removeCustomModel(Context context) {
        if (context == null) return;
        File files = context.getFilesDir();
        delete(new File(files, CUSTOM_ROOT));
        delete(new File(files, CUSTOM_ROOT + ".old"));
        delete(new File(files, CUSTOM_TMP));
    }

    void start() {
        if (thread != null) return;
        stopped = false;
        thread = new Thread(new Runnable() {
            @Override public void run() {
                recognize();
            }
        }, "xiboard-voice");
        thread.start();
    }

    void stop() {
        stopped = true;
        AudioRecord r = record;
        if (r != null) {
            try {
                r.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    private void recognize() {
        AudioRecord audio = null;
        Recognizer recognizer = null;
        try {
            status("Готовлю модель…");
            File modelDir = ensureModel();
            if (stopped) return;
            status("Загружаю модель…");
            Model model = model(modelDir);
            if (stopped) return;

            int min = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            int buffer = Math.max(min, SAMPLE_RATE / 5);
            audio = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, buffer * 2);
            if (audio.getState() != AudioRecord.STATE_INITIALIZED) {
                error("Микрофон занят или недоступен");
                return;
            }
            recognizer = new Recognizer(model, SAMPLE_RATE);
            record = audio;
            audio.startRecording();
            status("Говори…");

            short[] samples = new short[1600];
            StringBuilder text = new StringBuilder();
            long started = System.currentTimeMillis();
            long lastVoice = started;
            boolean heard = false;
            String lastPartial = "";

            while (!stopped) {
                int n = audio.read(samples, 0, samples.length);
                if (n <= 0) {
                    if (n == AudioRecord.ERROR_INVALID_OPERATION
                            || n == AudioRecord.ERROR_BAD_VALUE) break;
                    continue;
                }
                long now = System.currentTimeMillis();
                if (recognizer.acceptWaveForm(samples, n)) {
                    String part = text(recognizer.getResult(), "text");
                    if (!part.isEmpty()) {
                        if (text.length() > 0) text.append(' ');
                        text.append(part);
                        listener.onPartial(text.toString());
                        heard = true;
                        lastVoice = now;
                        lastPartial = "";
                    }
                }
                String partial = text(recognizer.getPartialResult(), "partial");
                if (!partial.isEmpty()) {
                    // Не продлеваем тишину одним и тем же «частичным»
                    // результатом: иначе непрерывная диктовка не делится
                    // на фразы, пока не упрётся в общий лимит времени.
                    if (!partial.equals(lastPartial)) {
                        lastPartial = partial;
                        heard = true;
                        lastVoice = now;
                    }
                    if (text.length() > 0) {
                        listener.onPartial(text + " " + partial);
                    } else {
                        listener.onPartial(partial);
                    }
                }
                if (energy(samples, n) > 650) {
                    heard = true;
                    lastVoice = now;
                }
                if (heard && now - lastVoice > (continuous ? 1200 : 2500)) {
                    if (!continuous) break;
                    // Непрерывная диктовка: дождались паузы и отдали
                    // готовую фразу, продолжая слушать дальше.
                    String tail = text(recognizer.getFinalResult(), "text");
                    if (!tail.isEmpty()) {
                        if (text.length() > 0) text.append(' ');
                        text.append(tail);
                    }
                    String segment = text.toString().trim();
                    text.setLength(0);
                    if (!segment.isEmpty()) listener.onSegment(segment);
                    listener.onPartial("");
                    heard = false;
                    lastPartial = "";
                }
                if (!heard && !continuous && now - started > 9000) break;
                // Долгая непрерывная сессия всё же заканчивается сама:
                // микрофон не должен оставаться включённым навсегда.
                if (continuous && now - started > 120_000) break;
            }

            String tail = text(recognizer.getFinalResult(), "text");
            if (!tail.isEmpty()) {
                if (text.length() > 0) text.append(' ');
                text.append(tail);
            }
            String result = text.toString().trim();
            if (result.isEmpty()) {
                if (stopped) {
                    listener.onResult("");
                } else {
                    error("Не расслышал. Попробуй ещё раз.");
                }
            } else {
                listener.onResult(result);
            }
        } catch (Throwable error) {
            error(message(error));
        } finally {
            record = null;
            if (recognizer != null) {
                try {
                    recognizer.close();
                } catch (Throwable ignored) {
                }
            }
            if (audio != null) {
                try {
                    audio.stop();
                } catch (Throwable ignored) {
                }
                audio.release();
            }
        }
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        if (text == null || text.trim().isEmpty()) {
            text = error.getClass().getSimpleName();
        }
        return "Ошибка распознавания: " + text;
    }

    private void status(String text) {
        if (!stopped) listener.onStatus(text);
    }

    private void error(String text) {
        if (!stopped) listener.onError(text);
    }

    private static int energy(short[] data, int count) {
        long sum = 0;
        for (int i = 0; i < count; i++) {
            sum += Math.abs((int) data[i]);
        }
        return count == 0 ? 0 : (int) (sum / count);
    }

    private static String text(String json, String key) {
        try {
            return new JSONObject(json).optString(key, "").trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static synchronized Model model(File dir) throws IOException {
        String path = dir.getAbsolutePath();
        if (sharedModel != null && path.equals(sharedModelPath)) {
            return sharedModel;
        }
        if (sharedModel != null) {
            try {
                sharedModel.close();
            } catch (Throwable ignored) {
            }
            sharedModel = null;
            sharedModelPath = null;
        }
        sharedModel = new Model(path);
        sharedModelPath = path;
        return sharedModel;
    }

    /** Распаковать модель один раз; при обрыве распаковка повторится. */
    private File ensureModel() throws IOException {
        synchronized (MODEL_LOCK) {
            File custom = customModelDir(context);
            if (custom != null) return custom;
            return ensureBundledLocked();
        }
    }

    private File ensureBundledLocked() throws IOException {
        File root = new File(context.getFilesDir(), "voice-model");
        File marker = new File(root, STAMP);
        File dir = new File(root, MODEL_NAME);
        if (dir.isDirectory() && marker.isFile()) return dir;

        File tmp = new File(context.getFilesDir(), "voice-model.tmp");
        delete(tmp);
        if (!tmp.mkdirs()) throw new IOException("нет места для модели");

        listener.onStatus("Распаковываю модель…");
        boolean done;
        try {
            done = extract(context.getAssets().open(ASSET), tmp,
                    new Progress() {
                        @Override public void onStatus(String text) {
                            if (!stopped) listener.onStatus(text);
                        }

                        @Override public boolean cancelled() {
                            return stopped;
                        }
                    });
        } catch (IOException e) {
            delete(tmp);
            if (stopped) return dir;
            throw e;
        }
        if (!done || stopped) {
            delete(tmp);
            return dir;
        }

        new File(tmp, STAMP).createNewFile();
        delete(root);
        if (!tmp.renameTo(root)) {
            delete(tmp);
            throw new IOException("не удалось установить модель");
        }
        return new File(root, MODEL_NAME);
    }

    /**
     * Потоково распаковать zip в dest. Возвращает false, если распаковку
     * отменили. Защита от путей вида ../ и абсолютных путей.
     */
    private static boolean extract(InputStream raw, File dest, Progress progress)
            throws IOException {
        ZipInputStream zip = new ZipInputStream(raw);
        byte[] buffer = new byte[65536];
        long done = 0;
        long lastReport = -1;
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (progress != null && progress.cancelled()) return false;
                String name = entry.getName();
                if (name == null || name.isEmpty()) continue;
                File target = new File(dest, name);
                String base = dest.getCanonicalPath();
                String path = target.getCanonicalPath();
                if (!path.equals(base) && !path.startsWith(base + File.separator)) {
                    continue;
                }
                if (entry.isDirectory()) {
                    target.mkdirs();
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null) parent.mkdirs();
                FileOutputStream out = new FileOutputStream(target);
                try {
                    int n;
                    while ((n = zip.read(buffer)) > 0) {
                        if (progress != null && progress.cancelled()) return false;
                        out.write(buffer, 0, n);
                        done += n;
                        long mb = done / (8L * 1024L * 1024L);
                        if (mb != lastReport) {
                            lastReport = mb;
                            if (progress != null) {
                                progress.onStatus("Распаковываю модель… "
                                        + (done / (1024L * 1024L)) + " МБ");
                            }
                        }
                    }
                } finally {
                    out.close();
                }
            }
        } finally {
            try {
                zip.close();
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    /** Найти папку модели Vosk внутри root (zip может содержать верхнюю папку). */
    private static File findModelDir(File dir, int depth) {
        if (dir == null || !dir.isDirectory() || depth < 0) return null;
        if (isModelDir(dir)) return dir;
        File[] items = dir.listFiles();
        if (items == null) return null;
        Arrays.sort(items, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getName().compareTo(b.getName());
            }
        });
        for (File item : items) {
            if (!item.isDirectory() || item.getName().startsWith(".")) continue;
            File found = findModelDir(item, depth - 1);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean isModelDir(File dir) {
        return new File(dir, "am/final.mdl").isFile()
                && new File(dir, "conf/model.conf").isFile();
    }

    private static void delete(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] items = file.listFiles();
            if (items != null) {
                for (File item : items) delete(item);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
