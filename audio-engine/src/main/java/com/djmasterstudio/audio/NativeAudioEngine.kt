package com.djmasterstudio.audio

object NativeAudioEngine {
    init {
        System.loadLibrary("dj_audio_engine")
    }

    fun start(): Boolean = nativeStart()
    fun stop() = nativeStop()

    fun getSampleRate(): Int = nativeGetSampleRate()
    fun getFramesPerBurst(): Int = nativeGetFramesPerBurst()
    fun getAudioApiName(): String = when (nativeGetAudioApi()) {
        1 -> "AAudio"
        2 -> "OpenSL ES"
        else -> "Stopped"
    }

    fun loadDeckPcm(deckIndex: Int, interleavedPcm: FloatArray, frameCount: Int) {
        nativeLoadDeckPcm(deckIndex, interleavedPcm, frameCount)
    }

    fun setDeckPlaying(deckIndex: Int, playing: Boolean) {
        nativeSetDeckPlaying(deckIndex, playing)
    }

    fun isDeckPlaying(deckIndex: Int): Boolean = nativeIsDeckPlaying(deckIndex)

    fun setDeckVolume(deckIndex: Int, volume: Float) {
        nativeSetDeckVolume(deckIndex, volume)
    }

    fun setDeckGain(deckIndex: Int, gainLinear: Float) {
        nativeSetDeckGain(deckIndex, gainLinear)
    }

    fun setDeckEq(deckIndex: Int, lowDb: Float, midDb: Float, highDb: Float) {
        nativeSetDeckEq(deckIndex, lowDb, midDb, highDb)
    }

    fun setDeckPlaybackRate(deckIndex: Int, rate: Double) {
        nativeSetDeckPlaybackRate(deckIndex, rate)
    }

    fun seekDeck(deckIndex: Int, frame: Double) {
        nativeSeekDeck(deckIndex, frame)
    }

    fun setDeckCue(deckIndex: Int, frame: Double) {
        nativeSetDeckCue(deckIndex, frame)
    }

    fun jumpToDeckCue(deckIndex: Int) {
        nativeJumpToDeckCue(deckIndex)
    }

    fun getDeckPositionFrames(deckIndex: Int): Double = nativeGetDeckPositionFrames(deckIndex)
    fun getDeckTotalFrames(deckIndex: Int): Long = nativeGetDeckTotalFrames(deckIndex)

    fun setCrossfader(value: Float) = nativeSetCrossfader(value)
    fun setMasterVolume(value: Float) = nativeSetMasterVolume(value)
    fun setMasterFilter(value: Float) = nativeSetMasterFilter(value)
    fun setMasterEcho(mix: Float, timeSec: Float, feedback: Float) =
        nativeSetMasterEcho(mix, timeSec, feedback)
    fun setMasterReverb(mix: Float) = nativeSetMasterReverb(mix)

    fun setRecording(enabled: Boolean) = nativeSetRecording(enabled)
    fun isRecording(): Boolean = nativeIsRecording()
    fun readRecordedFrames(outBuffer: FloatArray, maxFrames: Int): Int =
        nativeReadRecordedFrames(outBuffer, maxFrames)

    private external fun nativeStart(): Boolean
    private external fun nativeStop()
    private external fun nativeGetSampleRate(): Int
    private external fun nativeGetFramesPerBurst(): Int
    private external fun nativeGetAudioApi(): Int
    private external fun nativeLoadDeckPcm(deckIndex: Int, interleavedPcm: FloatArray, frameCount: Int)
    private external fun nativeSetDeckPlaying(deckIndex: Int, playing: Boolean)
    private external fun nativeIsDeckPlaying(deckIndex: Int): Boolean
    private external fun nativeSetDeckVolume(deckIndex: Int, volume: Float)
    private external fun nativeSetDeckGain(deckIndex: Int, gainLinear: Float)
    private external fun nativeSetDeckEq(deckIndex: Int, lowDb: Float, midDb: Float, highDb: Float)
    private external fun nativeSetDeckPlaybackRate(deckIndex: Int, rate: Double)
    private external fun nativeSeekDeck(deckIndex: Int, frame: Double)
    private external fun nativeSetDeckCue(deckIndex: Int, frame: Double)
    private external fun nativeJumpToDeckCue(deckIndex: Int)
    private external fun nativeGetDeckPositionFrames(deckIndex: Int): Double
    private external fun nativeGetDeckTotalFrames(deckIndex: Int): Long
    private external fun nativeSetCrossfader(value: Float)
    private external fun nativeSetMasterVolume(value: Float)
    private external fun nativeSetMasterFilter(value: Float)
    private external fun nativeSetMasterEcho(mix: Float, timeSec: Float, feedback: Float)
    private external fun nativeSetMasterReverb(mix: Float)
    private external fun nativeSetRecording(enabled: Boolean)
    private external fun nativeIsRecording(): Boolean
    private external fun nativeReadRecordedFrames(outBuffer: FloatArray, maxFrames: Int): Int
}