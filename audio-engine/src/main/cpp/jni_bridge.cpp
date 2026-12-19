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
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckPlaying(JNIEnv*, jobject, jint d, jboolean p) {
    gEngine.setDeckPlaying(static_cast<int32_t>(d), p == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeIsDeckPlaying(JNIEnv*, jobject, jint d) {
    return static_cast<jboolean>(gEngine.isDeckPlaying(static_cast<int32_t>(d)) ? JNI_TRUE : JNI_FALSE);
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckVolume(JNIEnv*, jobject, jint d, jfloat v) {
    gEngine.setDeckVolume(static_cast<int32_t>(d), static_cast<float>(v));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckGain(JNIEnv*, jobject, jint d, jfloat g) {
    gEngine.setDeckGain(static_cast<int32_t>(d), static_cast<float>(g));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckEq(JNIEnv*, jobject, jint d, jfloat lo, jfloat mid, jfloat hi) {
    gEngine.setDeckEq(static_cast<int32_t>(d), static_cast<float>(lo), static_cast<float>(mid), static_cast<float>(hi));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckPlaybackRate(JNIEnv*, jobject, jint d, jdouble rate) {
    gEngine.setDeckPlaybackRate(static_cast<int32_t>(d), static_cast<double>(rate));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSeekDeck(JNIEnv*, jobject, jint d, jdouble frame) {
    gEngine.seekDeck(static_cast<int32_t>(d), static_cast<double>(frame));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetDeckCue(JNIEnv*, jobject, jint d, jdouble frame) {
    gEngine.setDeckCue(static_cast<int32_t>(d), static_cast<double>(frame));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeJumpToDeckCue(JNIEnv*, jobject, jint d) {
    gEngine.jumpToDeckCue(static_cast<int32_t>(d));
}

JNIEXPORT jdouble JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetDeckPositionFrames(JNIEnv*, jobject, jint d) {
    return static_cast<jdouble>(gEngine.getDeckPositionFrames(static_cast<int32_t>(d)));
}

JNIEXPORT jlong JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeGetDeckTotalFrames(JNIEnv*, jobject, jint d) {
    return static_cast<jlong>(gEngine.getDeckTotalFrames(static_cast<int32_t>(d)));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetCrossfader(JNIEnv*, jobject, jfloat v) {
    gEngine.setCrossfader(static_cast<float>(v));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterVolume(JNIEnv*, jobject, jfloat v) {
    gEngine.setMasterVolume(static_cast<float>(v));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterFilter(JNIEnv*, jobject, jfloat v) {
    gEngine.setMasterFilter(static_cast<float>(v));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterEcho(JNIEnv*, jobject, jfloat mix, jfloat timeSec, jfloat fb) {
    gEngine.setMasterEcho(static_cast<float>(mix), static_cast<float>(timeSec), static_cast<float>(fb));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetMasterReverb(JNIEnv*, jobject, jfloat mix) {
    gEngine.setMasterReverb(static_cast<float>(mix));
}

JNIEXPORT void JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeSetRecording(JNIEnv*, jobject, jboolean enabled) {
    gEngine.setRecording(enabled == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeIsRecording(JNIEnv*, jobject) {
    return static_cast<jboolean>(gEngine.isRecording() ? JNI_TRUE : JNI_FALSE);
}

JNIEXPORT jint JNICALL
Java_com_djmasterstudio_audio_NativeAudioEngine_nativeReadRecordedFrames(JNIEnv* env, jobject, jfloatArray outBuf, jint maxFrames) {
    if (!outBuf || maxFrames <= 0) return 0;
    const jsize len = env->GetArrayLength(outBuf);
    const int32_t maxFromLen = static_cast<int32_t>(len / 2);
    const int32_t safeMax = (static_cast<int32_t>(maxFrames) < maxFromLen) ? static_cast<int32_t>(maxFrames) : maxFromLen;
    if (safeMax <= 0) return 0;
    jfloat* data = env->GetFloatArrayElements(outBuf, nullptr);
    if (!data) return 0;
    const int32_t read = gEngine.readRecordedFrames(data, safeMax);
    env->ReleaseFloatArrayElements(outBuf, data, 0);
    return static_cast<jint>(read);
}

} // extern "C"