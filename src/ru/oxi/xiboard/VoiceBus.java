package ru.oxi.xiboard;

import java.lang.ref.WeakReference;

/**
 * Передача распознанного текста из VoiceActivity в IME.
 * Оба класса живут в одном процессе. Если сервис в этот момент был
 * пересоздан, текст ждёт следующего подключения слушателя.
 */
final class VoiceBus {

    interface Listener {
        void onVoiceText(String text);
    }

    private static WeakReference<Listener> listener;
    private static String pending;

    private VoiceBus() {
    }

    static void setListener(Listener l) {
        listener = l == null ? null : new WeakReference<>(l);
        if (l == null || pending == null) return;
        String text = pending;
        pending = null;
        l.onVoiceText(text);
    }

    static void clearListener(Listener l) {
        Listener current = listener == null ? null : listener.get();
        if (current == l) listener = null;
    }

    static void deliver(String text) {
        if (text == null || text.trim().isEmpty()) return;
        Listener l = listener == null ? null : listener.get();
        if (l != null) {
            l.onVoiceText(text);
        } else {
            pending = text;
        }
    }
}
