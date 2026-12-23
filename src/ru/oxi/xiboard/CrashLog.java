package ru.oxi.xiboard;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Пишет стек ошибки в Download, потому что на Android 16 Termux больше
 * не видит logcat чужих приложений. Файл нужен только для диагностики:
 * в обычной работе ничего не создаётся.
 */
final class CrashLog {

    private static boolean installed;

    private CrashLog() {
    }

    static void install(final Context context) {
        if (installed) return;
        installed = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(
                new Thread.UncaughtExceptionHandler() {
                    @Override public void uncaughtException(Thread thread,
                                                            Throwable error) {
                        write(app, error);
                        if (previous != null) {
                            previous.uncaughtException(thread, error);
                        }
                    }
                });
    }

    static void write(Context context, Throwable error) {
        if (context == null || error == null) return;
        StringWriter buffer = new StringWriter();
        PrintWriter out = new PrintWriter(buffer);
        out.println("xiboard " + version(context));
        out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",
                Locale.ROOT).format(new Date()));
        error.printStackTrace(out);
        out.flush();
        String text = buffer.toString();
        if (text.length() > 120000) text = text.substring(0, 120000);
        save(context, text);
    }

    private static String version(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Последняя ошибка из приватной папки — без доступа к Download. */
    static String lastText(Context context) {
        if (context == null) return "";
        try (InputStream in = new FileInputStream(
                new File(context.getFilesDir(), "crash-last.txt"))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return new String(out.toByteArray(), "UTF-8");
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Приватная копия: настройки могут показать её без разрешений. */
    private static void saveLocal(Context context, String text) {
        try {
            FileOutputStream out = new FileOutputStream(
                    new File(context.getFilesDir(), "crash-last.txt"));
            out.write(text.getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    private static void save(Context context, String text) {
        saveLocal(context, text);
        String name = "xiboard-crash-"
                + new SimpleDateFormat("MMdd-HHmmss", Locale.ROOT)
                .format(new Date()) + ".txt";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/xiboard");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = null;
            try {
                uri = resolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return;
                OutputStream stream = resolver.openOutputStream(uri);
                if (stream == null) return;
                stream.write(text.getBytes("UTF-8"));
                stream.close();
                values.clear();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(uri, values, null, null);
            } catch (Throwable ignored) {
                if (uri != null) {
                    try {
                        resolver.delete(uri, null, null);
                    } catch (Throwable ignored2) {
                    }
                }
            }
            return;
        }
        try {
            File dir = new File(
                    Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS), "xiboard");
            if (!dir.exists() && !dir.mkdirs()) return;
            FileOutputStream stream = new FileOutputStream(new File(dir, name));
            stream.write(text.getBytes("UTF-8"));
            stream.close();
        } catch (Throwable ignored) {
        }
    }
}
