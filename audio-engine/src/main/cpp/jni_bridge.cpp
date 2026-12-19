#include <jni.h>

#include "AudioEngine.h"

namespace {
AudioEngine gEngine;
} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeStart(JNIEnv*, jobject) {
    return static_cast<jboolean>(gEngine.start() ? JNI_TRUE : JNI_FALSE);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeStop(JNIEnv*, jobject) {
    gEngine.stop();
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetSampleRate(JNIEnv*, jobject) {
    return static_cast<jint>(gEngine.getSampleRate());
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetFramesPerBurst(JNIEnv*, jobject) {
    return static_cast<jint>(gEngine.getFramesPerBurst());
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetAudioApi(JNIEnv*, jobject) {
    return static_cast<jint>(gEngine.getAudioApi());
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeLoadDeckPcm(
    JNIEnv* env, jobject, jint deckIndex, jfloatArray interleavedPcm, jint frameCount
) {
    if (!interleavedPcm || frameCount <= 0) return;
    jfloat* data = env->GetFloatArrayElements(interleavedPcm, nullptr);
    if (!data) return;
    gEngine.loadDeckPcm(static_cast<int32_t>(deckIndex), data, static_cast<int32_t>(frameCount));
    env->ReleaseFloatArrayElements(interleavedPcm, data, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckPlaying(
    JNIEnv*, jobject, jint deckIndex, jboolean playing
) {
    gEngine.setDeckPlaying(static_cast<int32_t>(deckIndex), playing == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeIsDeckPlaying(
    JNIEnv*, jobject, jint deckIndex
) {
    return static_cast<jboolean>(
        gEngine.isDeckPlaying(static_cast<int32_t>(deckIndex)) ? JNI_TRUE : JNI_FALSE
    );
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckVolume(
    JNIEnv*, jobject, jint deckIndex, jfloat volume
) {
    gEngine.setDeckVolume(static_cast<int32_t>(deckIndex), static_cast<float>(volume));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckGain(
    JNIEnv*, jobject, jint deckIndex, jfloat gainLinear
) {
    gEngine.setDeckGain(static_cast<int32_t>(deckIndex), static_cast<float>(gainLinear));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckEq(
    JNIEnv*, jobject, jint deckIndex, jfloat lowDb, jfloat midDb, jfloat highDb
) {
    gEngine.setDeckEq(
        static_cast<int32_t>(deckIndex),
        static_cast<float>(lowDb),
        static_cast<float>(midDb),
        static_cast<float>(highDb)
    );
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckPlaybackRate(
    JNIEnv*, jobject, jint deckIndex, jdouble rate
) {
    gEngine.setDeckPlaybackRate(static_cast<int32_t>(deckIndex), static_cast<double>(rate));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSeekDeck(
    JNIEnv*, jobject, jint deckIndex, jdouble frame
) {
    gEngine.seekDeck(static_cast<int32_t>(deckIndex), static_cast<double>(frame));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckCue(
    JNIEnv*, jobject, jint deckIndex, jdouble frame
) {
    gEngine.setDeckCue(static_cast<int32_t>(deckIndex), static_cast<double>(frame));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeJumpToDeckCue(
    JNIEnv*, jobject, jint deckIndex
) {
    gEngine.jumpToDeckCue(static_cast<int32_t>(deckIndex));
}

JNIEXPORT jdouble JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetDeckPositionFrames(
    JNIEnv*, jobject, jint deckIndex
) {
    return static_cast<jdouble>(gEngine.getDeckPositionFrames(static_cast<int32_t>(deckIndex)));
}

JNIEXPORT jlong JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetDeckTotalFrames(
    JNIEnv*, jobject, jint deckIndex
) {
    return static_cast<jlong>(gEngine.getDeckTotalFrames(static_cast<int32_t>(deckIndex)));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetCrossfader(
    JNIEnv*, jobject, jfloat value
) {
    gEngine.setCrossfader(static_cast<float>(value));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterVolume(
    JNIEnv*, jobject, jfloat value
) {
    gEngine.setMasterVolume(static_cast<float>(value));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterFilter(
    JNIEnv*, jobject, jfloat value
) {
    gEngine.setMasterFilter(static_cast<float>(value));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterEcho(
    JNIEnv*, jobject, jfloat mix, jfloat timeSec, jfloat feedback
) {
    gEngine.setMasterEcho(
        static_cast<float>(mix),
        static_cast<float>(timeSec),
        static_cast<float>(feedback)
    );
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterReverb(
    JNIEnv*, jobject, jfloat mix
) {
    gEngine.setMasterReverb(static_cast<float>(mix));
}

} // extern "C"