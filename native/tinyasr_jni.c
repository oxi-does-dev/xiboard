/*
 * JNI-мост между xiboard и tinyasr (https://github.com/dkaraush/tinyasr).
 * tinyasr — статическая Rust-библиотека с C API; здесь только тонкая
 * обёртка: загрузка моделей, сессия распознавания, tinylid и потоки.
 */
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "tinyasr.h"
#include "tinylid.h"

static void throw_io(JNIEnv *env, const char *message) {
    jclass cls = (*env)->FindClass(env, "java/io/IOException");
    if (cls != NULL) {
        (*env)->ThrowNew(env, cls, message != NULL ? message : "tinyasr error");
    }
}

static void throw_oom(JNIEnv *env) {
    jclass cls = (*env)->FindClass(env, "java/lang/OutOfMemoryError");
    if (cls != NULL) (*env)->ThrowNew(env, cls, "tinyasr: out of memory");
}

static uint8_t *read_all(const char *path, size_t *out_len) {
    FILE *f = fopen(path, "rb");
    if (f == NULL) return NULL;
    if (fseek(f, 0, SEEK_END) != 0) {
        fclose(f);
        return NULL;
    }
    long size = ftell(f);
    if (size <= 0) {
        fclose(f);
        return NULL;
    }
    if (fseek(f, 0, SEEK_SET) != 0) {
        fclose(f);
        return NULL;
    }
    uint8_t *data = (uint8_t *) malloc((size_t) size);
    if (data == NULL) {
        fclose(f);
        return NULL;
    }
    size_t got = fread(data, 1, (size_t) size, f);
    fclose(f);
    if (got != (size_t) size) {
        free(data);
        return NULL;
    }
    *out_len = (size_t) size;
    return data;
}

static jbyteArray new_json(JNIEnv *env, const char *text) {
    if (text == NULL) text = "[]";
    jsize len = (jsize) strlen(text);
    jbyteArray out = (*env)->NewByteArray(env, len);
    if (out == NULL) return NULL;
    (*env)->SetByteArrayRegion(env, out, 0, len, (const jbyte *) text);
    return out;
}

static float *get_floats(JNIEnv *env, jfloatArray array, jint count) {
    float *buf = (float *) malloc((size_t) count * sizeof(float));
    if (buf == NULL) {
        throw_oom(env);
        return NULL;
    }
    (*env)->GetFloatArrayRegion(env, array, 0, count, buf);
    if ((*env)->ExceptionCheck(env)) {
        free(buf);
        return NULL;
    }
    return buf;
}

JNIEXPORT jint JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeVersion(JNIEnv *env, jclass cls) {
    (void) env;
    (void) cls;
    return (jint) tinyasr_version();
}

/*
 * Прижать текущий поток к производительным ядрам и вернуть их число.
 * tinyasr запускает свои рабочие потоки с этой же affinity, поэтому
 * распознавание не тормозит на маленьких ядрах.
 */
JNIEXPORT jint JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativePinBigCores(JNIEnv *env, jclass cls) {
    (void) env;
    (void) cls;
    int cap[CPU_SETSIZE];
    int n = 0;
    int max = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (f == NULL) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max) max = cap[n];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    int big = 0;
    for (int i = 0; i < n; i++) {
        if (max > 0 && cap[i] * 10 >= max * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0) sched_setaffinity(0, sizeof set, &set);
    return (jint) big;
}

JNIEXPORT jlong JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeLoad(JNIEnv *env, jclass cls,
                                             jstring asrPath, jstring vadPath,
                                             jstring paraPath) {
    (void) cls;
    const char *asr = (*env)->GetStringUTFChars(env, asrPath, NULL);
    const char *vad = (*env)->GetStringUTFChars(env, vadPath, NULL);
    const char *para = paraPath != NULL
            ? (*env)->GetStringUTFChars(env, paraPath, NULL) : NULL;
    char err[512];
    err[0] = '\0';
    tinyasr_models *models = NULL;
    if (asr != NULL && vad != NULL) {
        models = tinyasr_load_file(asr, vad, err, sizeof err);
        if (models != NULL && para != NULL && para[0] != '\0') {
            if (!tinyasr_set_para_file(models, para, err, sizeof err)) {
                tinyasr_free(models);
                models = NULL;
            }
        }
    } else {
        strcpy(err, "не удалось открыть путь к модели");
    }
    if (asr != NULL) (*env)->ReleaseStringUTFChars(env, asrPath, asr);
    if (vad != NULL) (*env)->ReleaseStringUTFChars(env, vadPath, vad);
    if (para != NULL) (*env)->ReleaseStringUTFChars(env, paraPath, para);
    if (models == NULL) {
        if (err[0] == '\0') strcpy(err, "tinyasr: не удалось загрузить модель");
        throw_io(env, err);
        return 0;
    }
    return (jlong) (intptr_t) models;
}

JNIEXPORT void JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeSetThreads(JNIEnv *env, jclass cls,
                                                   jlong models, jint threads) {
    (void) env;
    (void) cls;
    tinyasr_set_threads((tinyasr_models *) (intptr_t) models,
                        (uint32_t) (threads > 0 ? threads : 1));
}

JNIEXPORT jstring JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeLangList(JNIEnv *env, jclass cls,
                                                 jlong models) {
    (void) cls;
    tinyasr_models *m = (tinyasr_models *) (intptr_t) models;
    char out[256];
    out[0] = '\0';
    uint32_t count = tinyasr_lang_count(m);
    size_t used = 0;
    for (uint32_t i = 0; i < count; i++) {
        const char *code = tinyasr_lang(m, i);
        if (code == NULL) continue;
        size_t len = strlen(code);
        if (used + len + 2 >= sizeof out) break;
        if (used > 0) out[used++] = ',';
        memcpy(out + used, code, len);
        used += len;
        out[used] = '\0';
    }
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT jlong JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeNewSession(JNIEnv *env, jclass cls,
                                                   jlong models, jstring lang,
                                                   jint beam, jboolean lowCpu) {
    (void) cls;
    const char *code = (*env)->GetStringUTFChars(env, lang, NULL);
    char err[512];
    err[0] = '\0';
    tinyasr_session *session = NULL;
    if (code != NULL) {
        session = tinyasr_session_new((tinyasr_models *) (intptr_t) models,
                                      code, NULL, (uint32_t) beam,
                                      lowCpu ? 1 : 0, err, sizeof err);
        (*env)->ReleaseStringUTFChars(env, lang, code);
    } else {
        strcpy(err, "нет языка распознавания");
    }
    if (session == NULL) {
        if (err[0] == '\0') strcpy(err, "tinyasr: не удалось начать сессию");
        throw_io(env, err);
        return 0;
    }
    return (jlong) (intptr_t) session;
}

JNIEXPORT jbyteArray JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativePush(JNIEnv *env, jclass cls,
                                             jlong session, jfloatArray pcm,
                                             jint count) {
    (void) cls;
    int n = count < 0 ? 0 : (int) count;
    jsize array_len = (*env)->GetArrayLength(env, pcm);
    if (n > array_len) n = array_len;
    if (n == 0) return new_json(env, "[]");
    float *buf = get_floats(env, pcm, n);
    if (buf == NULL) return NULL;
    const char *events = tinyasr_session_push(
            (tinyasr_session *) (intptr_t) session, buf, (size_t) n);
    jbyteArray out = new_json(env, events);
    free(buf);
    return out;
}

JNIEXPORT jbyteArray JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeFinish(JNIEnv *env, jclass cls,
                                               jlong session) {
    (void) cls;
    const char *events = tinyasr_session_finish(
            (tinyasr_session *) (intptr_t) session);
    return new_json(env, events);
}

JNIEXPORT void JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeFreeSession(JNIEnv *env, jclass cls,
                                                    jlong session) {
    (void) env;
    (void) cls;
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

JNIEXPORT void JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeFreeModels(JNIEnv *env, jclass cls,
                                                   jlong models) {
    (void) env;
    (void) cls;
    tinyasr_free((tinyasr_models *) (intptr_t) models);
}

JNIEXPORT jlong JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeLoadLid(JNIEnv *env, jclass cls,
                                                jstring lidPath, jstring vadPath) {
    (void) cls;
    const char *lid_file = (*env)->GetStringUTFChars(env, lidPath, NULL);
    const char *vad_file = (*env)->GetStringUTFChars(env, vadPath, NULL);
    uint8_t *lid_bytes = NULL;
    uint8_t *vad_bytes = NULL;
    size_t lid_len = 0;
    size_t vad_len = 0;
    TinylidModel *lid = NULL;
    if (lid_file != NULL && vad_file != NULL) {
        lid_bytes = read_all(lid_file, &lid_len);
        vad_bytes = read_all(vad_file, &vad_len);
    }
    if (lid_bytes != NULL) lid = tinylid_load(lid_bytes, lid_len);
    if (lid != NULL && vad_bytes != NULL) {
        if (tinylid_set_vad(lid, vad_bytes, vad_len) != 0) {
            tinylid_free(lid);
            lid = NULL;
        }
    } else if (lid != NULL) {
        tinylid_free(lid);
        lid = NULL;
    }
    if (lid_file != NULL) (*env)->ReleaseStringUTFChars(env, lidPath, lid_file);
    if (vad_file != NULL) (*env)->ReleaseStringUTFChars(env, vadPath, vad_file);
    free(lid_bytes);
    free(vad_bytes);
    if (lid == NULL) {
        throw_io(env, "tinyasr: не удалось загрузить tinylid/silero-vad");
        return 0;
    }
    return (jlong) (intptr_t) lid;
}

JNIEXPORT jstring JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeDetect(JNIEnv *env, jclass cls,
                                               jlong lid, jfloatArray pcm,
                                               jint count, jstring candidates) {
    (void) cls;
    int n = count < 0 ? 0 : (int) count;
    jsize array_len = (*env)->GetArrayLength(env, pcm);
    if (n > array_len) n = array_len;
    if (n == 0) return NULL;
    float *buf = get_floats(env, pcm, n);
    if (buf == NULL) return NULL;
    const char *cand = (*env)->GetStringUTFChars(env, candidates, NULL);
    char lang[32];
    lang[0] = '\0';
    float prob = 0;
    int32_t r = cand != NULL
            ? tinylid_detect((const TinylidModel *) (intptr_t) lid, buf,
                             (size_t) n, cand, lang, sizeof lang, &prob)
            : 0;
    if (cand != NULL) (*env)->ReleaseStringUTFChars(env, candidates, cand);
    free(buf);
    if (r != 1 || lang[0] == '\0') return NULL;
    /* Возвращаем "код|вероятность", чтобы Java знала уверенность. */
    char out[64];
    snprintf(out, sizeof out, "%s|%.4f", lang, (double) prob);
    return (*env)->NewStringUTF(env, out);
}

JNIEXPORT void JNICALL
Java_ru_oxi_xiboard_TinyAsrNative_nativeFreeLid(JNIEnv *env, jclass cls,
                                                jlong lid) {
    (void) env;
    (void) cls;
    tinylid_free((TinylidModel *) (intptr_t) lid);
}
