package ru.oxi.xiboard;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Офлайн-распознавание речи на tinyasr (Zipformer INT4) с определением
 * языка через tinylid и VAD Silero. Внутри APK лежит модель en-ru-uk
 * (русский, английский, украинский); при первом запуске она
 * распаковывается в память приложения. В настройках можно импортировать
 * другую модель tinyasr (.tzf или .tzf.gz) — она хранится в приватной
 * папке приложения и используется вместо встроенной.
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

    private static final String ASSETS = "tinyasr";
    private static final String ASR_ASSET = "en-ru-uk.tzf.gz";
    private static final String VAD_ASSET = "silero_vad.onnx.gz";
    private static final String LID_ASSET = "tinylid.bin.gz";
    private static final String ASR_FILE = "en-ru-uk.tzf";
    private static final String VAD_FILE = "silero_vad.onnx";
    private static final String LID_FILE = "tinylid.bin";
    private static final String BUNDLED_ROOT = "tinyasr-model";
    private static final String BUNDLED_TMP = "tinyasr-model.tmp";
    private static final String BUNDLED_STAMP = ".ready-v1";
    private static final String CUSTOM_ROOT = "tinyasr-custom";
    private static final String CUSTOM_TMP = "tinyasr-custom.tmp";
    private static final int SAMPLE_RATE = 16000;
    private static final int MAX_LANG_SECONDS = 30;
    private static final int MAX_LANG_SAMPLES = SAMPLE_RATE * MAX_LANG_SECONDS;

    private static final Object MODEL_LOCK = new Object();
    private static long sharedModels;
    private static String sharedModelsKey;
    private static long sharedLid;
    private static String sharedLidKey;

    private final Context context;
    private final Listener listener;
    private final boolean continuous;
    private final String keyboardLang;
    private volatile boolean stopped;
    private volatile AudioRecord record;
    private Thread thread;

    private final StringBuilder committed = new StringBuilder();
    private String partialWords = "";
    private String shownPartial = "";
    private final float[] langAudio = new float[MAX_LANG_SAMPLES];
    private int langLen;
    private int lastDetectLen;
    private boolean segmentInserted;
    private long session;
    private String currentLang = "";
    private List<String> modelLangs = new ArrayList<>();
    private boolean finishRequested;
    private boolean heard;

    VoiceEngine(Context context, Listener listener, boolean continuous, String keyboardLang) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.continuous = continuous;
        this.keyboardLang = keyboardLang;
    }

    /** Папка импортированной модели или null, если её нет. */
    static File customModelDir(Context context) {
        if (context == null) return null;
        File dir = new File(context.getFilesDir(), CUSTOM_ROOT);
        return new File(dir, "model.tzf").isFile() ? dir : null;
    }

    static boolean hasCustomModel(Context context) {
        return customModelDir(context) != null;
    }

    static String activeModelName(Context context) {
        return hasCustomModel(context)
                ? "tinyasr (своя модель)"
                : "tinyasr en-ru-uk (ru, en, uk)";
    }

    /** Установить свою модель tinyasr из .tzf или .tzf.gz. Старая заменяется только после проверки. */
    static File installCustomModel(Context context, InputStream raw,
                                   Progress progress) throws IOException {
        if (context == null || raw == null) throw new IOException("нет файла модели");
        File files = context.getFilesDir();
        File tmp = new File(files, CUSTOM_TMP);
        delete(tmp);
        boolean ok = false;
        try {
            if (progress != null) progress.onStatus("Распаковываю модель…");
            File helpers = ensureBundledLocked(context, progress);
            InputStream in = raw;
            PushbackInputStream push = new PushbackInputStream(raw, 2);
            byte[] magic = new byte[2];
            int got = push.read(magic);
            if (got > 0) push.unread(magic, 0, got);
            in = push;
            if (got == 2 && (magic[0] & 0xff) == 0x1f && (magic[1] & 0xff) == 0x8b) {
                in = new GZIPInputStream(push, 65536);
            }
            long total = 0;
            long lastMb = -1;
            try {
                FileOutputStream out = new FileOutputStream(tmp);
                try {
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = in.read(buffer)) > 0) {
                        if (progress != null && progress.cancelled()) {
                            throw new IOException("импорт отменён");
                        }
                        out.write(buffer, 0, n);
                        total += n;
                        long mb = total / (4L * 1024L * 1024L);
                        if (mb != lastMb) {
                            lastMb = mb;
                            if (progress != null) {
                                progress.onStatus("Читаю модель… "
                                        + (total / (1024L * 1024L)) + " МБ");
                            }
                        }
                    }
                } finally {
                    try {
                        out.close();
                    } catch (Throwable ignored) {
                    }
                }
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
            if (total < 1024 * 1024) throw new IOException("файл слишком маленький для модели tinyasr");
            if (progress != null) progress.onStatus("Проверяю модель…");
            long probe = 0;
            try {
                probe = TinyAsrNative.nativeLoad(tmp.getAbsolutePath(),
                        new File(helpers, VAD_FILE).getAbsolutePath(), null);
            } catch (IOException e) {
                throw new IOException("не подходит модель tinyasr: " + message(e));
            }
            if (probe == 0) throw new IOException("не подходит модель tinyasr");
            String langs = TinyAsrNative.nativeLangList(probe);
            TinyAsrNative.nativeFreeModels(probe);
            if (langs == null || langs.trim().isEmpty()) {
                throw new IOException("в модели tinyasr нет языков");
            }
            File dir = new File(files, CUSTOM_ROOT);
            File old = new File(files, CUSTOM_ROOT + ".old");
            delete(old);
            if (dir.exists() && !dir.renameTo(old)) {
                throw new IOException("не удалось заменить модель");
            }
            if (!dir.mkdirs()) {
                if (old.exists()) old.renameTo(dir);
                throw new IOException("нет места для модели");
            }
            if (!tmp.renameTo(new File(dir, "model.tzf"))) {
                delete(dir);
                if (old.exists()) old.renameTo(dir);
                throw new IOException("не удалось установить модель");
            }
            delete(old);
            ok = true;
            invalidateSharedModels();
            return dir;
        } finally {
            if (!ok) delete(tmp);
        }
    }

    static void removeCustomModel(Context context) {
        if (context == null) return;
        File files = context.getFilesDir();
        delete(new File(files, CUSTOM_ROOT));
        delete(new File(files, CUSTOM_ROOT + ".old"));
        delete(new File(files, CUSTOM_TMP));
        invalidateSharedModels();
    }

    private static void invalidateSharedModels() {
        synchronized (MODEL_LOCK) {
            if (sharedModels != 0) {
                TinyAsrNative.nativeFreeModels(sharedModels);
                sharedModels = 0;
                sharedModelsKey = null;
            }
        }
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
        try {
            status("Готовлю модель…");
            int bigCores = TinyAsrNative.nativePinBigCores();
            File dir = ensureBundled();
            if (stopped) return;
            status("Загружаю модель…");
            File custom = customModelDir(context);
            File asr = custom != null ? new File(custom, "model.tzf") : new File(dir, ASR_FILE);
            File vad = new File(dir, VAD_FILE);
            File lidFile = new File(dir, LID_FILE);
            long models = models(asr, vad, bigCores);
            if (stopped) return;
            String langsCsv = TinyAsrNative.nativeLangList(models);
            modelLangs = splitLangs(langsCsv);
            if (modelLangs.isEmpty()) throw new IOException("в модели tinyasr нет языков");
            long lid = lid(lidFile, vad);
            currentLang = fallbackLanguage(modelLangs, keyboardLang);
            if (stopped) return;
            session = TinyAsrNative.nativeNewSession(models, currentLang, 0, false);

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
            record = audio;
            audio.startRecording();
            status("Говори…");

            short[] samples = new short[1600];
            float[] chunk = new float[1600];
            long started = System.currentTimeMillis();
            long lastVoice = started;

            while (!stopped) {
                int n = audio.read(samples, 0, samples.length);
                if (n <= 0) {
                    if (n == AudioRecord.ERROR_INVALID_OPERATION
                            || n == AudioRecord.ERROR_BAD_VALUE) break;
                    continue;
                }
                long now = System.currentTimeMillis();
                for (int i = 0; i < n; i++) chunk[i] = samples[i] / 32768f;
                appendLanguageAudio(chunk, n);
                byte[] events = TinyAsrNative.nativePush(session, chunk, n);
                handleEvents(events, now);
                if (stopped) break;
                // Язык определяем и в непрерывной диктовке — до первой
                // вставленной фразы (после неё сессию уже не перезапускаем).
                maybeDetect(models, lid, false);
                if (finishRequested) break;
                if (energy(samples, n) > 650) {
                    heard = true;
                    lastVoice = now;
                }
                if (!continuous && heard && now - lastVoice > 2500) break;
                if (!continuous && !heard && now - started > 9000) break;
                if (continuous && now - started > 120_000) break;
            }

            if (session != 0) {
                if (!continuous) maybeDetect(models, lid, true);
                if (session != 0) {
                    handleEvents(TinyAsrNative.nativeFinish(session),
                            System.currentTimeMillis());
                }
            }
            String rest = committed.toString().trim();
            if (continuous) {
                listener.onResult("");
            } else if (!rest.isEmpty()) {
                listener.onResult(rest);
            } else if (stopped) {
                listener.onResult("");
            } else {
                error("Не расслышал. Попробуй ещё раз.");
            }
        } catch (Throwable error) {
            if (stopped) {
                listener.onResult("");
            } else {
                error(message(error));
            }
        } finally {
            record = null;
            if (session != 0) {
                try {
                    TinyAsrNative.nativeFreeSession(session);
                } catch (Throwable ignored) {
                }
                session = 0;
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

    private void appendLanguageAudio(float[] chunk, int n) {
        if (langLen >= MAX_LANG_SAMPLES) return;
        int take = Math.min(n, MAX_LANG_SAMPLES - langLen);
        System.arraycopy(chunk, 0, langAudio, langLen, take);
        langLen += take;
    }

    /** Определить язык по накопленному аудио; при уверенности перезапустить сессию. */
    private void maybeDetect(long models, long lid, boolean atFinish) throws Exception {
        if (lid == 0 || langLen == 0 || modelLangs.size() <= 1) return;
        if (continuous && segmentInserted) return;
        float seconds = langLen / (float) SAMPLE_RATE;
        float threshold;
        if (atFinish) {
            threshold = 0.4f;
        } else {
            if (seconds < 2.5f) return;
            if (lastDetectLen > 0 && langLen - lastDetectLen < SAMPLE_RATE * 2) return;
            threshold = seconds < 5f ? 0.75f : 0.6f;
        }
        lastDetectLen = langLen;
        String candidates = joinLangs(modelLangs);
        String found = TinyAsrNative.nativeDetect(lid, langAudio, langLen, candidates);
        if (found == null) return;
        int bar = found.indexOf('|');
        String code = bar >= 0 ? found.substring(0, bar) : found;
        float prob = 0f;
        if (bar >= 0) {
            try {
                prob = Float.parseFloat(found.substring(bar + 1));
            } catch (Throwable ignored) {
            }
        }
        if (prob < threshold) return;
        String matched = null;
        for (String known : modelLangs) {
            if (known.equalsIgnoreCase(code)) {
                matched = known;
                break;
            }
        }
        if (matched == null || matched.equalsIgnoreCase(currentLang)) return;
        switchLanguage(matched, models);
    }

    private void switchLanguage(String language, long models) throws Exception {
        if (session != 0) {
            TinyAsrNative.nativeFreeSession(session);
            session = 0;
        }
        currentLang = language;
        committed.setLength(0);
        partialWords = "";
        shownPartial = "";
        finishRequested = false;
        session = TinyAsrNative.nativeNewSession(models, currentLang, 0, false);
        float[] chunk = new float[1600];
        int step = chunk.length;
        for (int off = 0; off < langLen; off += step) {
            int n = Math.min(step, langLen - off);
            System.arraycopy(langAudio, off, chunk, 0, n);
            byte[] events = TinyAsrNative.nativePush(session, chunk, n);
            handleEvents(events, System.currentTimeMillis());
        }
    }

    private void handleEvents(byte[] data, long now) throws Exception {
        if (data == null || data.length == 0) return;
        String json = new String(data, StandardCharsets.UTF_8);
        if (json.isEmpty()) return;
        JSONArray events = new JSONArray(json);
        for (int i = 0; i < events.length(); i++) {
            JSONObject e = events.optJSONObject(i);
            if (e == null) continue;
            String type = e.optString("type", "");
            if ("commit".equals(type)) {
                JSONArray words = e.optJSONArray("words");
                if (continuous) {
                    String segment = wordsText(words);
                    committed.setLength(0);
                    partialWords = "";
                    if (!segment.isEmpty()) {
                        segmentInserted = true;
                        listener.onSegment(segment);
                    }
                    updatePartial(now);
                } else {
                    appendWords(committed, words);
                    updatePartial(now);
                }
            } else if ("partial".equals(type)) {
                StringBuilder sb = new StringBuilder();
                appendWords(sb, e.optJSONArray("open"));
                appendWords(sb, e.optJSONArray("tail"));
                partialWords = sb.toString();
                updatePartial(now);
            } else if ("eou".equals(type)) {
                double p = e.optDouble("p", 0);
                if (!continuous && p > 0.5) {
                    int total = committed.length() + partialWords.length();
                    if (total > 0) finishRequested = true;
                }
            } else if ("replace".equals(type)) {
                if (!continuous) {
                    committed.setLength(0);
                    appendWords(committed, e.optJSONArray("words"));
                    updatePartial(now);
                }
            }
        }
        if (committed.length() > 0 || !partialWords.isEmpty()) heard = true;
    }

    private void updatePartial(long now) {
        String display;
        if (committed.length() == 0) {
            display = partialWords;
        } else if (partialWords.isEmpty()) {
            display = committed.toString();
        } else {
            display = committed + " " + partialWords;
        }
        display = display.trim();
        if (display.equals(shownPartial)) return;
        shownPartial = display;
        if (!display.isEmpty()) heard = true;
        listener.onPartial(display);
    }

    private static void appendWords(StringBuilder sb, JSONArray words) {
        if (words == null) return;
        for (int i = 0; i < words.length(); i++) {
            JSONObject w = words.optJSONObject(i);
            if (w == null) continue;
            String text = w.optString("text", "");
            if (text.isEmpty()) continue;
            boolean join = w.optBoolean("join", false);
            if (!join && sb.length() > 0) sb.append(' ');
            sb.append(text);
        }
    }

    private static String wordsText(JSONArray words) {
        StringBuilder sb = new StringBuilder();
        appendWords(sb, words);
        return sb.toString().trim();
    }

    private static List<String> splitLangs(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) return out;
        for (String item : csv.split(",")) {
            String s = item.trim();
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
        return out;
    }

    private static String joinLangs(List<String> langs) {
        StringBuilder sb = new StringBuilder();
        for (String lang : langs) {
            if (sb.length() > 0) sb.append(',');
            sb.append(lang);
        }
        return sb.toString();
    }

    private static String fallbackLanguage(List<String> langs, String keyboard) {
        if (langs.isEmpty()) return "ru";
        String want = null;
        if (keyboard != null) {
            String lower = keyboard.toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith("ru")) want = "ru";
            else if (lower.startsWith("en")) want = "en";
            else if (lower.startsWith("uk")) want = "uk";
            else want = lower;
        }
        if (want != null) {
            for (String lang : langs) {
                if (lang.equalsIgnoreCase(want)) return lang;
                int dash = lang.indexOf('-');
                String base = dash > 0 ? lang.substring(0, dash) : lang;
                if (base.equalsIgnoreCase(want)) return lang;
            }
        }
        for (String lang : langs) {
            if (lang.equalsIgnoreCase("ru")) return lang;
        }
        return langs.get(0);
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

    /** Распаковать встроенные модели один раз; при обрыве распаковка повторится. */
    private File ensureBundled() throws IOException {
        return ensureBundledLocked(context, null);
    }

    private static File ensureBundledLocked(Context context, Progress progress) throws IOException {
        synchronized (MODEL_LOCK) {
            Context ctx = context;
            if (ctx == null) {
                throw new IOException("нет контекста для моделей tinyasr");
            }
            File root = new File(ctx.getFilesDir(), BUNDLED_ROOT);
            if (validBundled(root)) return root;
            File tmp = new File(ctx.getFilesDir(), BUNDLED_TMP);
            delete(tmp);
            if (!tmp.mkdirs()) throw new IOException("нет места для модели tinyasr");
            boolean ok = false;
            try {
                unpack(ctx, ASR_ASSET, new File(tmp, ASR_FILE), progress, "Распаковываю модель tinyasr");
                unpack(ctx, VAD_ASSET, new File(tmp, VAD_FILE), progress, "Распаковываю VAD");
                unpack(ctx, LID_ASSET, new File(tmp, LID_FILE), progress, "Распаковываю tinylid");
                try {
                    new File(tmp, BUNDLED_STAMP).createNewFile();
                } catch (IOException ignored) {
                }
                delete(root);
                if (!tmp.renameTo(root)) throw new IOException("не удалось установить модель tinyasr");
                ok = true;
                return root;
            } finally {
                if (!ok) delete(tmp);
            }
        }
    }

    private static boolean validBundled(File dir) {
        return dir.isDirectory()
                && new File(dir, BUNDLED_STAMP).isFile()
                && new File(dir, ASR_FILE).isFile()
                && new File(dir, VAD_FILE).isFile()
                && new File(dir, LID_FILE).isFile();
    }

    private static void unpack(Context ctx, String asset, File dest,
                               Progress progress, String label) throws IOException {
        InputStream raw = ctx.getAssets().open(ASSETS + "/" + asset);
        GZIPInputStream in = new GZIPInputStream(raw, 65536);
        long done = 0;
        long lastMb = -1;
        boolean ok = false;
        try {
            FileOutputStream out = new FileOutputStream(dest);
            try {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    if (progress != null && progress.cancelled()) {
                        throw new IOException("распаковка отменена");
                    }
                    out.write(buffer, 0, n);
                    done += n;
                    long mb = done / (4L * 1024L * 1024L);
                    if (mb != lastMb) {
                        lastMb = mb;
                        if (progress != null) {
                            progress.onStatus(label + "… " + (done / (1024L * 1024L)) + " МБ");
                        }
                    }
                }
            } finally {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            ok = true;
        } finally {
            try {
                in.close();
            } catch (Throwable ignored) {
            }
            if (!ok) delete(dest);
        }
    }

    /** Общая ленивая загрузка моделей tinyasr (около 120 МБ RAM). */
    private static long models(File asr, File vad, int bigCores) throws IOException {
        synchronized (MODEL_LOCK) {
            String key = asr.getAbsolutePath() + "|" + vad.getAbsolutePath();
            if (sharedModels != 0 && key.equals(sharedModelsKey)) return sharedModels;
            if (sharedModels != 0) {
                TinyAsrNative.nativeFreeModels(sharedModels);
                sharedModels = 0;
                sharedModelsKey = null;
            }
            long ptr = TinyAsrNative.nativeLoad(asr.getAbsolutePath(),
                    vad.getAbsolutePath(), null);
            TinyAsrNative.nativeSetThreads(ptr, Math.max(1, bigCores));
            sharedModels = ptr;
            sharedModelsKey = key;
            return ptr;
        }
    }

    /** Общий tinylid с тем же Silero VAD. */
    private static long lid(File lidFile, File vad) throws IOException {
        synchronized (MODEL_LOCK) {
            String key = lidFile.getAbsolutePath() + "|" + vad.getAbsolutePath();
            if (sharedLid != 0 && key.equals(sharedLidKey)) return sharedLid;
            if (sharedLid != 0) {
                TinyAsrNative.nativeFreeLid(sharedLid);
                sharedLid = 0;
                sharedLidKey = null;
            }
            long ptr = TinyAsrNative.nativeLoadLid(lidFile.getAbsolutePath(),
                    vad.getAbsolutePath());
            sharedLid = ptr;
            sharedLidKey = key;
            return ptr;
        }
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
