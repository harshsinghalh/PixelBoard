// SPDX-License-Identifier: GPL-3.0-only
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include "tinyasr.h"

#define JNI(name) Java_com_akshaykadam_pixelboard_extension_glass_TinyEngine_##name
typedef struct {
    tinyasr_models *models;
    tinyasr_session *session;
} Engine;

static double seconds(void) {
    struct timespec t = {0};
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (double)t.tv_sec + t.tv_nsec * 1e-9;
}

static void dispose(Engine *e) {
    if (!e) return;
    tinyasr_session_free(e->session);
    tinyasr_free(e->models);
    free(e);
}

static void fail(JNIEnv *env, const char *reason) {
    if (!(*env)->ExceptionCheck(env)) {
        jclass type = (*env)->FindClass(env, "java/lang/IllegalStateException");
        if (type) (*env)->ThrowNew(env, type, reason);
    }
}

JNIEXPORT jlong JNICALL JNI(open)(JNIEnv *env, jclass owner, jstring model, jstring vad, jstring lang) {
    (void)owner;
    Engine *e = calloc(1, sizeof(Engine));
    if (!e || tinyasr_version() != 10) {
        free(e);
        fail(env, "TinyASR initialization failed");
        return 0;
    }
    const char *m = (*env)->GetStringUTFChars(env, model, NULL);
    const char *v = m ? (*env)->GetStringUTFChars(env, vad, NULL) : NULL;
    const char *l = v ? (*env)->GetStringUTFChars(env, lang, NULL) : NULL;
    char err[512] = {0};
    if (l) e->models = tinyasr_load_file(m, v, err, sizeof(err));
    if (e->models) {
        // One inference thread. Leave the other cores available for the IME and renderer.
        e->session = tinyasr_session_new(e->models, l, seconds, 2, 1, err, sizeof(err));
    }
    if (l) (*env)->ReleaseStringUTFChars(env, lang, l);
    if (v) (*env)->ReleaseStringUTFChars(env, vad, v);
    if (m) (*env)->ReleaseStringUTFChars(env, model, m);
    if (!e->session) {
        dispose(e);
        fail(env, "Cannot open local model or language");
        return 0;
    }
    return (jlong)(intptr_t)e;
}

// JSON is standard UTF-8. NewStringUTF expects modified UTF-8 and loses supplementary characters.
JNIEXPORT jbyteArray JNICALL JNI(step)(JNIEnv *env, jclass owner, jlong handle, jshortArray pcm, jint n) {
    (void)owner;
    Engine *e = (Engine *)(intptr_t)handle;
    if (!e || n < 0 || n > 1600 || (pcm ? n > (*env)->GetArrayLength(env, pcm) : n != 0)) {
        fail(env, "Invalid speech frame");
        return NULL;
    }
    const char *events;
    if (pcm) {
        jshort samples[1600];
        float input[1600];
        (*env)->GetShortArrayRegion(env, pcm, 0, n, samples);
        if ((*env)->ExceptionCheck(env)) return NULL;
        for (int i = 0; i < n; ++i) input[i] = samples[i] * (1.0f/32768);
        events = tinyasr_session_push(e->session, input, n);
    } else {
        events = tinyasr_session_finish(e->session);
    }
    if (!events) {
        fail(env, "Speech session failed");
        return NULL;
    }
    if (strcmp(events, "[]") == 0) return NULL;
    jsize len = (jsize)strlen(events);
    jbyteArray result = (*env)->NewByteArray(env, len);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, len, (const jbyte *)events);
    return result;
}

JNIEXPORT void JNICALL JNI(release)(JNIEnv *env, jclass owner, jlong handle) {
    (void)owner; (void)env;
    dispose((Engine *)(intptr_t)handle);
}
