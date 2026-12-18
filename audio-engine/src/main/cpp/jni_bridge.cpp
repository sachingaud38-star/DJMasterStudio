#include <jni.h>
#include <cstdint>

#include "AudioEngine.h"

namespace {
AudioEngine gEngine;
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeStart(JNIEnv*, jobject) {
    return gEngine.start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeStop(JNIEnv*, jobject) {
    gEngine.stop();
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetSampleRate(JNIEnv*, jobject) {
    return gEngine.getSampleRate();
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetFramesPerBurst(JNIEnv*, jobject) {
    return gEngine.getFramesPerBurst();
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetAudioApi(JNIEnv*, jobject) {
    return gEngine.getAudioApi();
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeLoadDeckPcm(
    JNIEnv* env,
    jobject,
    jint deckIndex,
    jfloatArray interleavedPcm,
    jint frameCount
) {
    if (!interleavedPcm || frameCount <= 0) return;
    jfloat* samples = env->GetFloatArrayElements(interleavedPcm, nullptr);
    if (!samples) return;
    gEngine.getDeck(deckIndex).loadPcm(samples, static_cast<int64_t>(frameCount));
    env->ReleaseFloatArrayElements(interleavedPcm, samples, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckPlaying(
    JNIEnv*,
    jobject,
    jint deckIndex,
    jboolean playing
) {
    gEngine.getDeck(deckIndex).setPlaying(playing == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeIsDeckPlaying(
    JNIEnv*,
    jobject,
    jint deckIndex
) {
    return gEngine.getDeck(deckIndex).isPlaying() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckVolume(
    JNIEnv*,
    jobject,
    jint deckIndex,
    jfloat volume
) {
    gEngine.getDeck(deckIndex).setVolume(volume);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckPlaybackRate(
    JNIEnv*,
    jobject,
    jint deckIndex,
    jdouble rate
) {
    gEngine.getDeck(deckIndex).setPlaybackRate(rate);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSeekDeck(
    JNIEnv*,
    jobject,
    jint deckIndex,
    jdouble frame
) {
    gEngine.getDeck(deckIndex).seekToFrame(frame);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckCue(
    JNIEnv*,
    jobject,
    jint deckIndex,
    jdouble frame
) {
    gEngine.getDeck(deckIndex).setCueFrame(frame);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeJumpToDeckCue(
    JNIEnv*,
    jobject,
    jint deckIndex
) {
    gEngine.getDeck(deckIndex).jumpToCue();
}

JNIEXPORT jdouble JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetDeckPositionFrames(
    JNIEnv*,
    jobject,
    jint deckIndex
) {
    return gEngine.getDeck(deckIndex).getPositionFrames();
}

JNIEXPORT jlong JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetDeckTotalFrames(
    JNIEnv*,
    jobject,
    jint deckIndex
) {
    return static_cast<jlong>(gEngine.getDeck(deckIndex).getTotalFrames());
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetCrossfader(
    JNIEnv*,
    jobject,
    jfloat value
) {
    gEngine.setCrossfader(value);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterVolume(
    JNIEnv*,
    jobject,
    jfloat value
) {
    gEngine.setMasterVolume(value);
}

}