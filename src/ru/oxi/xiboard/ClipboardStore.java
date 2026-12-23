package ru.oxi.xiboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


/**
 * История буфера обмена: последние копии, закреплённые сверху.
 *
 * <p>История лежит в файле {@code files/clips.json}, а не в
 * SharedPreferences: лимиты можно выключить, и тогда история растёт
 * сколько угодно. Обычные копии подчиняются настройкам «сколько копий»,
 * «общий размер» и «срок хранения»; закреплённые не стареют, а
 * скриншоты и другие картинки хранятся всегда и не вытесняются.</p>
 *
 * <p>Картинки копируются в {@code files/clips/}: снимок экрана останется
 * в истории, даже если удалить его из галереи. Вставка идёт через
 * {@link ClipImagesProvider}, поэтому чужие приложения получают
 * только временный доступ на чтение.</p>
 */
final class ClipboardStore {

    private static final String NAME = "xiboard_clips";
    private static final String OLD_KEY = "items";
    private static final String FILE = "clips.json";
    private static final String DIR = "clips";

    static final int MAX_ITEMS = 60;
    static final int MAX_CHARS = 200_000;
    static final int MAX_TEXT = 20_000;

    static final class Clip {
        final String text;
        final long time;
        final boolean pinned;
        /** Скриншот: хранится всегда, лимиты на него не действуют. */
        final boolean shot;
        /** Имя файла в files/clips или готовый content:// URI. */
        final String image;
        final String mime;
        /** Исходный URI — чтобы не сохранить один снимок дважды. */
        final String source;

        Clip(String text, long time, boolean pinned) {
            this(text, time, pinned, false, null, null, null);
        }

        Clip(String text, long time, boolean pinned, boolean shot,
             String image, String mime, String source) {
            this.text = text == null ? "" : text;
            this.time = time;
            this.pinned = pinned;
            this.shot = shot;
            this.image = image;
            this.mime = mime;
            this.source = source;
        }

        boolean hasImage() {
            return image != null && !image.isEmpty();
        }

        /** URI для вставки: свой файл через провайдер или исходный. */
        Uri uri(Context c) {
            if (!hasImage()) return null;
            if (image.startsWith("content://") || image.startsWith("file://")) {
                return Uri.parse(image);
            }
            return ClipImagesProvider.uri(image);
        }
    }

    private static final Comparator<Clip> ORDER = new Comparator<Clip>() {
        @Override public int compare(Clip a, Clip b) {
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
            return a.time < b.time ? 1 : (a.time == b.time ? 0 : -1);
        }
    };

    /** Настройки хранения. 0 в любом поле — без ограничения. */
    static final class Limits {
        final int items;
        final int chars;
        final long ageMs;

        Limits(int items, int chars, long ageMs) {
            this.items = Math.max(0, items);
            this.chars = Math.max(0, chars);
            this.ageMs = Math.max(0, ageMs);
        }

        static Limits of(Context c) {
            return new Limits(Prefs.clipItems(c), Prefs.clipChars(c),
                    Prefs.clipDays(c) * 86_400_000L);
        }
    }

    private final Context ctx;
    private final File file;
    private final File dir;
    private final SharedPreferences sp;
    private final Object lock = new Object();

    ClipboardStore(Context c) {
        ctx = c.getApplicationContext();
        file = new File(ctx.getFilesDir(), FILE);
        dir = new File(ctx.getFilesDir(), DIR);
        sp = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    List<Clip> list() {
        synchronized (lock) {
            List<Clip> parsed = read();
            List<Clip> fitted = fit(parsed, Limits.of(ctx));
            // Старые записи могли выйти за лимиты или срок — подрезаем.
            if (fitted.size() != parsed.size()) save(fitted);
            return fitted;
        }
    }

    void add(String raw) {
        String text = clip(raw);
        if (text.isEmpty()) return;

        synchronized (lock) {
            List<Clip> items = read();
            boolean pinned = false;
            for (int i = items.size() - 1; i >= 0; i--) {
                Clip c = items.get(i);
                if (!c.hasImage() && c.text.equals(text)) {
                    pinned = c.pinned;
                    items.remove(i);
                }
            }
            items.add(0, new Clip(text, System.currentTimeMillis(), pinned));
            save(fit(items, Limits.of(ctx)));
        }
    }

    /**
     * Сохранить картинку: копия ложится в files/clips, в историю —
     * запись с именем файла. Скриншоты ({@code shot}) не вытесняются.
     * Возвращает сохранённую запись или null, если прочитать не вышло.
     */
    Clip addImage(Uri source, String mime, boolean shot) {
        if (source == null) return null;
        String src = source.toString();

        synchronized (lock) {
            List<Clip> items = read();
            for (Clip c : items) {
                if (src.equals(c.source)) return c;
            }
            String name = copy(source, mime, shot);
            if (name == null) return null;
            Clip clip = new Clip("", System.currentTimeMillis(), true,
                    shot, name, mime == null ? "image/*" : mime, src);
            items.add(0, clip);
            save(fit(items, Limits.of(ctx)));
            return clip;
        }
    }

    void togglePin(String text) {
        synchronized (lock) {
            List<Clip> items = read();
            for (int i = 0; i < items.size(); i++) {
                Clip c = items.get(i);
                if (!c.hasImage() && c.text.equals(text)) {
                    items.set(i, new Clip(c.text, c.time, !c.pinned,
                            c.shot, c.image, c.mime, c.source));
                    break;
                }
            }
            save(items);
        }
    }

    void remove(String text) {
        synchronized (lock) {
            List<Clip> items = read();
            for (int i = items.size() - 1; i >= 0; i--) {
                Clip c = items.get(i);
                if (!c.hasImage() && c.text.equals(text)) {
                    items.remove(i);
                    dropFile(c);
                }
            }
            save(items);
        }
    }

    /** Удалить конкретную запись: у картинок текст пустой. */
    void remove(Clip clip) {
        if (clip == null) return;
        synchronized (lock) {
            List<Clip> items = read();
            for (int i = items.size() - 1; i >= 0; i--) {
                if (same(items.get(i), clip)) {
                    Clip gone = items.remove(i);
                    dropFile(gone);
                }
            }
            save(items);
        }
    }

    void clear() {
        synchronized (lock) {
            sp.edit().remove(OLD_KEY).apply();
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
    }

    boolean isEmpty() {
        return list().isEmpty();
    }

    /** Размер файла картинки в байтах; для чужих URI — 0. */
    long sizeOf(Clip clip) {
        if (clip == null || !clip.hasImage()) return 0;
        if (clip.image.startsWith("content://") || clip.image.startsWith("file://")) {
            return 0;
        }
        File f = new File(dir, clip.image);
        return f.isFile() ? f.length() : 0;
    }

    /** Сколько занимают сохранённые картинки. */
    long totalBytes() {
        long sum = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isFile()) sum += f.length();
            }
        }
        return sum;
    }

    /**
     * Уменьшить сохранённые снимки: большая сторона до 1600 px,
     * JPEG 82. Экономит место, не трогая текстовую историю.
     *
     * @return сколько байт освободилось
     */
    long compressShots() {
        synchronized (lock) {
            List<Clip> items = read();
            long saved = 0;
            boolean changed = false;
            for (int i = 0; i < items.size(); i++) {
                Clip c = items.get(i);
                if (!c.hasImage() || c.image.startsWith("content://")
                        || c.image.startsWith("file://")) continue;
                File old = new File(dir, c.image);
                if (!old.isFile()) continue;
                File shrunk = shrink(old);
                if (shrunk == null) continue;
                long before = old.length();
                long after = shrunk.length();
                if (after >= before) {
                    //noinspection ResultOfMethodCallIgnored
                    shrunk.delete();
                    continue;
                }
                //noinspection ResultOfMethodCallIgnored
                old.delete();
                items.set(i, new Clip(c.text, c.time, c.pinned, c.shot,
                        shrunk.getName(), "image/jpeg", c.source));
                saved += before - after;
                changed = true;
            }
            if (changed) save(items);
            return saved;
        }
    }

    private File shrink(File source) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(source.getAbsolutePath(), bounds);
            int w = bounds.outWidth, h = bounds.outHeight;
            if (w <= 0 || h <= 0) return null;
            int sample = 1;
            while (Math.max(w, h) / (sample * 2) >= 1600) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeFile(
                    source.getAbsolutePath(), opts);
            if (bitmap == null) return null;
            int max = Math.max(bitmap.getWidth(), bitmap.getHeight());
            if (max > 1600) {
                float scale = 1600f / max;
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                        Math.max(1, Math.round(bitmap.getWidth() * scale)),
                        Math.max(1, Math.round(bitmap.getHeight() * scale)), true);
                if (scaled != bitmap) bitmap.recycle();
                bitmap = scaled;
            }
            String name = "shot-" + System.currentTimeMillis()
                    + "-" + Math.abs(source.getName().hashCode() % 1000) + ".jpg";
            File target = new File(dir, name);
            FileOutputStream out = new FileOutputStream(target);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out);
            out.close();
            bitmap.recycle();
            return target;
        } catch (Throwable error) {
            return null;
        }
    }

    private static boolean same(Clip a, Clip b) {
        if (a.hasImage() || b.hasImage()) {
            return a.hasImage() && b.hasImage()
                    && a.image.equals(b.image)
                    && a.time == b.time;
        }
        return a.text.equals(b.text) && a.time == b.time;
    }

    /** Сколько копий и символов реально влезает в историю. */
    static List<Clip> fit(List<Clip> items) {
        return fit(items, new Limits(MAX_ITEMS, MAX_CHARS, 0));
    }

    /**
     * Отбор с учётом лимитов. Скриншоты не считаются и не удаляются;
     * закреплённые не стареют; остальные подчиняются количеству,
     * размеру и сроку. 0 — соответствующего ограничения нет.
     */
    static List<Clip> fit(List<Clip> items, Limits limits) {
        List<Clip> sorted = new ArrayList<>(items);
        Collections.sort(sorted, ORDER);
        Limits lim = limits == null ? new Limits(MAX_ITEMS, MAX_CHARS, 0) : limits;

        List<Clip> out = new ArrayList<>(
                lim.items > 0 ? Math.min(sorted.size(), lim.items) : sorted.size());
        Set<String> seen = new HashSet<>();
        int count = 0;
        long chars = 0;
        long now = System.currentTimeMillis();
        for (Clip c : sorted) {
            if (c == null) continue;
            boolean image = c.hasImage();
            if (!image && c.text.isEmpty()) continue;
            String key = image ? "i:" + c.image : "t:" + c.text;
            if (!seen.add(key)) continue;

            if (c.shot) {
                out.add(c);
                continue;
            }
            if (lim.ageMs > 0 && !c.pinned && now - c.time > lim.ageMs) continue;
            if (lim.items > 0 && count >= lim.items) continue;
            long size = image ? 0 : c.text.length();
            if (lim.chars > 0 && chars + size > lim.chars) continue;
            out.add(c);
            count++;
            chars += size;
        }
        return out;
    }

    /**
     * Первая строка/фрагмент для показа в списке. Не копирует весь
     * огромный текст: читает только до {@code max} видимых символов.
     */
    static String preview(String raw, int max) {
        if (raw == null || max <= 0) return "";
        StringBuilder b = new StringBuilder(Math.min(raw.length(), max + 2));
        boolean space = false;
        boolean more = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            boolean whitespace = Character.isWhitespace(c)
                    || Character.isSpaceChar(c);
            if (whitespace) {
                if (b.length() > 0) space = true;
                continue;
            }
            if (b.length() >= max) {
                more = true;
                break;
            }
            if (space) {
                b.append(' ');
                space = false;
                if (b.length() >= max) {
                    more = true;
                    break;
                }
            }
            if (!Character.isISOControl(c)) b.append(c);
        }
        if (more) {
            // Не разрезаем эмодзи пополам: иначе в подписи будет «квадрат».
            if (b.length() > 0
                    && Character.isHighSurrogate(b.charAt(b.length() - 1))) {
                b.setLength(b.length() - 1);
            }
            b.append('\u2026');
        }
        return b.toString();
    }

    /** Обрезать один фрагмент до лимита, не копируя его целиком. */
    static String clip(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        int start = 0;
        int end = raw.length();
        while (start < end && raw.charAt(start) <= ' ') start++;
        while (end > start && raw.charAt(end - 1) <= ' ') end--;
        if (start >= end) return "";
        if (end - start > MAX_TEXT) end = start + MAX_TEXT;
        return raw.substring(start, end);
    }

    // ------------------------------------------------------------- файлы

    private List<Clip> read() {
        List<Clip> out = new ArrayList<>();
        if (file.isFile()) {
            try (InputStream in = new FileInputStream(file)) {
                parse(readAll(in), out);
                return out;
            } catch (Exception ignored) {
                // битый файл не должен ломать клавиатуру
            }
        }
        // Один раз переносим историю из старой версии в SharedPreferences.
        String old = sp.getString(OLD_KEY, "");
        if (old != null && !old.isEmpty()) {
            parse(old, out);
            sp.edit().remove(OLD_KEY).apply();
            save(out);
        }
        return out;
    }

    private static void parse(String json, List<Clip> out) {
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                String text = o.optString("t", "");
                String image = o.optString("img", "");
                if (text.isEmpty() && image.isEmpty()) continue;
                out.add(new Clip(text, o.optLong("time", 0),
                        o.optBoolean("pin", false),
                        o.optBoolean("shot", false),
                        image.isEmpty() ? null : image,
                        o.optString("mime", null),
                        o.optString("src", null)));
            }
        } catch (Exception ignored) {
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private void save(List<Clip> items) {
        List<Clip> fitted = fit(items, Limits.of(ctx));
        JSONArray out = new JSONArray();
        for (Clip c : fitted) {
            try {
                JSONObject o = new JSONObject();
                if (!c.text.isEmpty()) o.put("t", c.text);
                o.put("time", c.time);
                o.put("pin", c.pinned);
                if (c.shot) o.put("shot", true);
                if (c.hasImage()) o.put("img", c.image);
                if (c.mime != null && !c.mime.isEmpty()) o.put("mime", c.mime);
                if (c.source != null && !c.source.isEmpty()) o.put("src", c.source);
                out.put(o);
            } catch (Exception ignored) {
            }
        }
        File temp = new File(file.getParentFile(), FILE + ".tmp");
        try (OutputStream os = new FileOutputStream(temp)) {
            os.write(out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return;
        }
        if (!temp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            //noinspection ResultOfMethodCallIgnored
            temp.renameTo(file);
        }
    }

    private String copy(Uri source, String mime, boolean shot) {
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        String ext = extension(mime);
        String name = (shot ? "shot-" : "img-") + System.currentTimeMillis()
                + "-" + Math.abs(source.hashCode() % 1000) + ext;
        File target = new File(dir, name);
        InputStream in = null;
        OutputStream out = null;
        try {
            in = ctx.getContentResolver().openInputStream(source);
            if (in == null) return null;
            out = new FileOutputStream(target);
            byte[] buffer = new byte[8192];
            int n;
            long total = 0;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                total += n;
            }
            out.flush();
            if (total == 0) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                return null;
            }
            return name;
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
            if (out != null) try { out.close(); } catch (Exception ignored) { }
        }
    }

    private void dropFile(Clip clip) {
        if (clip == null || !clip.hasImage()) return;
        if (clip.image.startsWith("content://") || clip.image.startsWith("file://")) return;
        //noinspection ResultOfMethodCallIgnored
        new File(dir, clip.image).delete();
    }

    static String extension(String mime) {
        String m = mime == null ? "" : mime.toLowerCase(java.util.Locale.ROOT);
        if (m.contains("png")) return ".png";
        if (m.contains("webp")) return ".webp";
        if (m.contains("gif")) return ".gif";
        if (m.contains("heic") || m.contains("heif")) return ".heic";
        if (m.contains("bmp")) return ".bmp";
        return ".jpg";
    }
}
