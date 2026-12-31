#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>

#if TINYASR_LINKED
#include "tinyasr.h"
#endif

#define LOG_TAG "TinyAsrJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static void throwRuntimeException(JNIEnv *env, const char *message) {
    jclass exClass = (*env)->FindClass(env, "java/lang/RuntimeException");
    if (exClass != NULL) {
        (*env)->ThrowNew(env, exClass, message ? message : "Unknown TinyASR native error");
    }
}

JNIEXPORT jboolean JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeIsEngineLinked(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
#if TINYASR_LINKED
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jint JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeVersion(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
#if TINYASR_LINKED
    return (jint)tinyasr_version();
#else
    return 0;
#endif
}

JNIEXPORT jlong JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeLoadModel(
    JNIEnv *env,
    jobject thiz,
    jstring jAsrPath,
    jstring jVadPath,
    jint threads
) {
    (void)thiz;
#if TINYASR_LINKED
    if (jAsrPath == NULL || jVadPath == NULL) {
        throwRuntimeException(env, "ASR path and VAD path must not be null");
        return 0;
    }

    const char *asrPath = (*env)->GetStringUTFChars(env, jAsrPath, NULL);
    const char *vadPath = (*env)->GetStringUTFChars(env, jVadPath, NULL);

    char err[512];
    err[0] = '\0';

    LOGI("Loading TinyASR model: %s with VAD: %s (threads=%d)", asrPath, vadPath, (int)threads);
    tinyasr_models *models = tinyasr_load_file(asrPath, vadPath, err, sizeof(err));

    (*env)->ReleaseStringUTFChars(env, jAsrPath, asrPath);
    (*env)->ReleaseStringUTFChars(env, jVadPath, vadPath);

    if (models == NULL) {
        LOGE("tinyasr_load_file failed: %s", err);
        throwRuntimeException(env, err[0] ? err : "Failed to load TinyASR model");
        return 0;
    }

    if (threads > 1) {
        tinyasr_set_threads(models, (uint32_t)threads);
    }

    return (jlong)(uintptr_t)models;
#else
    (void)jAsrPath;
    (void)jVadPath;
    (void)threads;
    throwRuntimeException(
        env,
        "TinyASR native library (libtinyasr.a) is not linked in this build. "
        "Run scripts/build-tinyasr-android.ps1 or build via GitHub Actions."
    );
    return 0;
#endif
}

JNIEXPORT void JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeFreeModel(
    JNIEnv *env,
    jobject thiz,
    jlong modelHandle
) {
    (void)env;
    (void)thiz;
#if TINYASR_LINKED
    if (modelHandle != 0) {
        tinyasr_models *models = (tinyasr_models *)(uintptr_t)modelHandle;
        tinyasr_free(models);
        LOGI("Freed TinyASR model handle");
    }
#else
    (void)modelHandle;
#endif
}

JNIEXPORT jlong JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeSessionNew(
    JNIEnv *env,
    jobject thiz,
    jlong modelHandle,
    jstring jLang,
    jint beam,
    jboolean lowCpu
) {
    (void)thiz;
#if TINYASR_LINKED
    if (modelHandle == 0 || jLang == NULL) {
        throwRuntimeException(env, "Invalid model handle or language code");
        return 0;
    }

    tinyasr_models *models = (tinyasr_models *)(uintptr_t)modelHandle;
    const char *lang = (*env)->GetStringUTFChars(env, jLang, NULL);
    char err[512];
    err[0] = '\0';

    tinyasr_session *session = tinyasr_session_new(
        models,
        lang,
        NULL,
        (uint32_t)(beam >= 0 ? beam : 0),
        lowCpu ? 1 : 0,
        err,
        sizeof(err)
    );

    (*env)->ReleaseStringUTFChars(env, jLang, lang);

    if (session == NULL) {
        LOGE("tinyasr_session_new failed: %s", err);
        throwRuntimeException(env, err[0] ? err : "Failed to create TinyASR session");
        return 0;
    }

    return (jlong)(uintptr_t)session;
#else
    (void)modelHandle;
    (void)jLang;
    (void)beam;
    (void)lowCpu;
    throwRuntimeException(env, "TinyASR native library is not linked.");
    return 0;
#endif
}

JNIEXPORT jstring JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeSessionPush(
    JNIEnv *env,
    jobject thiz,
    jlong sessionHandle,
    jfloatArray jPcm,
    jint length
) {
    (void)thiz;
#if TINYASR_LINKED
    if (sessionHandle == 0 || jPcm == NULL || length <= 0) {
        return (*env)->NewStringUTF(env, "[]");
    }

    tinyasr_session *session = (tinyasr_session *)(uintptr_t)sessionHandle;
    jfloat *pcm = (*env)->GetFloatArrayElements(env, jPcm, NULL);
    if (pcm == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }

    const char *json = tinyasr_session_push(session, (const float *)pcm, (size_t)length);
    (*env)->ReleaseFloatArrayElements(env, jPcm, pcm, JNI_ABORT);

    if (json == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    return (*env)->NewStringUTF(env, json);
#else
    (void)sessionHandle;
    (void)jPcm;
    (void)length;
    return (*env)->NewStringUTF(env, "[]");
#endif
}

JNIEXPORT jstring JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeSessionFinish(
    JNIEnv *env,
    jobject thiz,
    jlong sessionHandle
) {
    (void)thiz;
#if TINYASR_LINKED
    if (sessionHandle == 0) {
        return (*env)->NewStringUTF(env, "[]");
    }
    tinyasr_session *session = (tinyasr_session *)(uintptr_t)sessionHandle;
    const char *json = tinyasr_session_finish(session);
    if (json == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    return (*env)->NewStringUTF(env, json);
#else
    (void)sessionHandle;
    return (*env)->NewStringUTF(env, "[]");
#endif
}

JNIEXPORT void JNICALL
Java_com_voicetranslate_app_asr_TinyAsrBridge_nativeSessionFree(
    JNIEnv *env,
    jobject thiz,
    jlong sessionHandle
) {
    (void)env;
    (void)thiz;
#if TINYASR_LINKED
    if (sessionHandle != 0) {
        tinyasr_session *session = (tinyasr_session *)(uintptr_t)sessionHandle;
        tinyasr_session_free(session);
    }
#else
    (void)sessionHandle;
#endif
}
