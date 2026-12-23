package ru.oxi.xiboard;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/**
 * Экспорт и импорт настроек в один JSON-файл. Внутри — все значения
 * SharedPreferences и личный словарь. Раскладки и история буфера
 * не переносятся: это отдельные файлы и они привязаны к устройству.
 */
final class Backup {

    private static final String FOLDER = "xiboard";

    private Backup() {
    }

    /** Куда положили файл (для сообщения пользователю). */
    static final class Exported {
        final String name;
        final String where;

        Exported(String name, String where) {
            this.name = name;
            this.where = where;
        }
    }

    static Exported export(Context context) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "xiboard");
        root.put("version", version(context));
        root.put("time", System.currentTimeMillis());

        SharedPreferences sp = Prefs.of(context);
        JSONObject prefs = new JSONObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            Object value = e.getValue();
            if (value instanceof Boolean || value instanceof Integer
                    || value instanceof Long || value instanceof Float
                    || value instanceof String) {
                prefs.put(e.getKey(), value);
            }
        }
        root.put("prefs", prefs);

        JSONObject words = new JSONObject();
        for (Map.Entry<String, Integer> e : WordStore.all(context).entrySet()) {
            words.put(e.getKey(), e.getValue());
        }
        root.put("words", words);

        String name = "xiboard-settings-"
                + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT)
                .format(new Date()) + ".json";
        String text = root.toString(2);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values);
            if (uri == null) throw new Exception("не удалось создать файл");
            try {
                OutputStream out = resolver.openOutputStream(uri);
                if (out == null) throw new Exception("нет доступа к файлу");
                out.write(text.getBytes("UTF-8"));
                out.close();
                values.clear();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(uri, values, null, null);
            } catch (Exception e) {
                try {
                    resolver.delete(uri, null, null);
                } catch (Exception ignored) {
                }
                throw e;
            }
            return new Exported(name, "Download/" + FOLDER);
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), FOLDER);
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("нет папки Download");
        File file = new File(dir, name);
        FileOutputStream out = new FileOutputStream(file);
        out.write(text.getBytes("UTF-8"));
        out.close();
        return new Exported(name, file.getAbsolutePath());
    }

    /** Применить настройки из выбранного файла. */
    static int importFrom(Context context, Uri uri) throws Exception {
        if (uri == null) throw new Exception("файл не выбран");
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("не удалось открыть файл");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) > 0) buffer.write(chunk, 0, n);
        in.close();

        String raw = new String(buffer.toByteArray(), "UTF-8");
        if (raw.length() > 4_000_000) throw new Exception("файл слишком большой");
        JSONObject root = new JSONObject(raw);
        if (!"xiboard".equals(root.optString("app"))) {
            throw new Exception("это не файл настроек xiboard");
        }

        SharedPreferences.Editor editor = Prefs.of(context).edit();
        JSONObject prefs = root.optJSONObject("prefs");
        int count = 0;
        if (prefs != null) {
            java.util.Iterator<String> keys = prefs.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = prefs.opt(key);
                if (value instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) value);
                } else if (value instanceof Integer) {
                    editor.putInt(key, (Integer) value);
                } else if (value instanceof Long) {
                    editor.putLong(key, (Long) value);
                } else if (value instanceof Number) {
                    editor.putFloat(key, ((Number) value).floatValue());
                } else if (value instanceof String) {
                    editor.putString(key, (String) value);
                } else {
                    continue;
                }
                count++;
            }
        }
        editor.apply();

        JSONObject words = root.optJSONObject("words");
        if (words != null) {
            java.util.Map<String, Integer> map = new java.util.LinkedHashMap<>();
            java.util.Iterator<String> keys = words.keys();
            while (keys.hasNext()) {
                String word = keys.next();
                int times = words.optInt(word, 0);
                if (times > 0) map.put(word, times);
            }
            WordStore.replaceAll(context, map);
        }
        return count;
    }

    private static String version(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
