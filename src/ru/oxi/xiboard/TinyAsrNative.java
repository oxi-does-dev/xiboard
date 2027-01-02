package ru.oxi.xiboard;

import java.io.IOException;

/** JNI-обёртка tinyasr (см. native/tinyasr_jni.c). */
final class TinyAsrNative {

    static {
        System.loadLibrary("tinyasr_jni");
    }

    private TinyAsrNative() {
    }

    static native int nativeVersion();

    static native int nativePinBigCores();

    static native long nativeLoad(String asrPath, String vadPath, String paraPath)
            throws IOException;

    static native void nativeSetThreads(long models, int threads);

    static native String nativeLangList(long models);

    static native long nativeNewSession(long models, String lang, int beam,
                                        boolean lowCpu) throws IOException;

    static native byte[] nativePush(long session, float[] pcm, int count);

    static native byte[] nativeFinish(long session);

    static native void nativeFreeSession(long session);

    static native void nativeFreeModels(long models);

    static native long nativeLoadLid(String lidPath, String vadPath)
            throws IOException;

    /** Возвращает "код|вероятность" или null. */
    static native String nativeDetect(long lid, float[] pcm, int count,
                                      String candidates);

    static native void nativeFreeLid(long lid);
}
