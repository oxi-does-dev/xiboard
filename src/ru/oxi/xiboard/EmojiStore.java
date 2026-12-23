package ru.oxi.xiboard;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Недавние эмодзи: последние использованные показываются первыми. */
final class EmojiStore {

    private static final String NAME = "xiboard_emoji";
    private static final String KEY = "recent";
    private static final int MAX = 29;

    private EmojiStore() {
    }

    static List<String> recent(Context c) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(
                    c.getSharedPreferences(NAME, Context.MODE_PRIVATE)
                            .getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                String e = a.optString(i, "");
                if (!e.isEmpty()) out.add(e);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void add(Context c, String emoji) {
        if (emoji == null || emoji.isEmpty()) return;
        List<String> items = recent(c);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).equals(emoji)) items.remove(i);
        }
        items.add(0, emoji);
        while (items.size() > MAX) items.remove(items.size() - 1);

        JSONArray a = new JSONArray();
        for (String e : items) a.put(e);
        SharedPreferences sp = c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
        sp.edit().putString(KEY, a.toString()).apply();
    }

    static boolean isEmoji(String text) {
        if (text == null || text.isEmpty()) return false;
        if (text.length() > 1) return true;
        char ch = text.charAt(0);
        return (ch >= 0x2600 && ch <= 0x27BF)
                || (ch >= 0x2B00 && ch <= 0x2BFF)
                || (ch >= 0x1F000 && ch <= 0x1FAFF);
    }
}
