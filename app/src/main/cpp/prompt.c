#include <jni.h>
#include "c-api.h"

#define BRIDGE(name) Java_cn_suisheng_prompt_Speech_##name

JNIEXPORT jlong JNICALL BRIDGE(create)(JNIEnv *env, jclass type, jstring model, jstring tokens,
                                      jstring decoder, jstring joiner) {
    jstring inputs[] = {model, tokens, decoder, joiner};
    const char *paths[4] = {0};
    const SherpaOnnxOnlineRecognizer *engine = NULL;
    int count = decoder ? 4 : 2;
    for (int i = 0; i < count; ++i) {
        paths[i] = (*env)->GetStringUTFChars(env, inputs[i], NULL);
        if (!paths[i]) goto cleanup;
    }
    SherpaOnnxOnlineRecognizerConfig config = {0};
    config.feat_config.sample_rate = 16000;
    config.feat_config.feature_dim = 80;
    config.model_config.num_threads = 2;
    config.model_config.provider = "cpu";
    config.model_config.tokens = paths[1];
    if (decoder) {
        config.model_config.transducer.encoder = paths[0];
        config.model_config.transducer.decoder = paths[2];
        config.model_config.transducer.joiner = paths[3];
        config.decoding_method = "modified_beam_search";
        config.max_active_paths = 4;
        config.model_config.modeling_unit = "cjkchar";
        config.hotwords_score = 1.35f;
    } else {
        config.model_config.zipformer2_ctc.model = paths[0];
        config.decoding_method = "greedy_search";
    }
    config.enable_endpoint = 1;
    config.rule1_min_trailing_silence = 2.4f;
    config.rule2_min_trailing_silence = decoder ? 0.8f : 0.85f;
    config.rule3_min_utterance_length = 30.0f;
    engine = SherpaOnnxCreateOnlineRecognizer(&config);
cleanup:
    for (int i = 0; i < count; ++i) {
        if (paths[i]) (*env)->ReleaseStringUTFChars(env, inputs[i], paths[i]);
    }
    return (jlong)(intptr_t)engine;
}

JNIEXPORT jlong JNICALL BRIDGE(openStream)(JNIEnv *env, jclass type, jlong engine, jstring words) {
    const SherpaOnnxOnlineRecognizer *r = (const SherpaOnnxOnlineRecognizer *)(intptr_t)engine;
    if (!words || !(*env)->GetStringLength(env, words)) {
        return (jlong)(intptr_t)SherpaOnnxCreateOnlineStream(r);
    }
    const char *utf = (*env)->GetStringUTFChars(env, words, NULL);
    if (!utf) return 0;
    const SherpaOnnxOnlineStream *stream = SherpaOnnxCreateOnlineStreamWithHotwords(r, utf);
    (*env)->ReleaseStringUTFChars(env, words, utf);
    return (jlong)(intptr_t)stream;
}

JNIEXPORT jstring JNICALL BRIDGE(decode)(JNIEnv *env, jclass type, jlong engine,
        jlong stream, jfloatArray samples, jint count) {
    const SherpaOnnxOnlineRecognizer *r = (const SherpaOnnxOnlineRecognizer *)(intptr_t)engine;
    const SherpaOnnxOnlineStream *s = (const SherpaOnnxOnlineStream *)(intptr_t)stream;
    jfloat *audio = (*env)->GetFloatArrayElements(env, samples, NULL);
    if (!audio) return NULL;
    SherpaOnnxOnlineStreamAcceptWaveform(s, 16000, audio, count);
    (*env)->ReleaseFloatArrayElements(env, samples, audio, JNI_ABORT);
    if (!SherpaOnnxIsOnlineStreamReady(r, s)) return NULL;
    do {
        SherpaOnnxDecodeOnlineStream(r, s);
    } while (SherpaOnnxIsOnlineStreamReady(r, s));
    const SherpaOnnxOnlineRecognizerResult *result = SherpaOnnxGetOnlineStreamResult(r, s);
    if (!result) return NULL;
    jstring text = (*env)->NewStringUTF(env, result->text ? result->text : "");
    SherpaOnnxDestroyOnlineRecognizerResult(result);
    return text;
}

JNIEXPORT jboolean JNICALL BRIDGE(endpoint)(JNIEnv *env, jclass type, jlong engine, jlong stream) {
    const SherpaOnnxOnlineRecognizer *r = (const SherpaOnnxOnlineRecognizer *)(intptr_t)engine;
    const SherpaOnnxOnlineStream *s = (const SherpaOnnxOnlineStream *)(intptr_t)stream;
    if (!SherpaOnnxOnlineStreamIsEndpoint(r, s)) return JNI_FALSE;
    SherpaOnnxOnlineStreamReset(r, s);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL BRIDGE(closeStream)(JNIEnv *env, jclass type, jlong stream) {
    SherpaOnnxDestroyOnlineStream((const SherpaOnnxOnlineStream *)(intptr_t)stream);
}

JNIEXPORT void JNICALL BRIDGE(destroy)(JNIEnv *env, jclass type, jlong engine) {
    SherpaOnnxDestroyOnlineRecognizer((const SherpaOnnxOnlineRecognizer *)(intptr_t)engine);
}
