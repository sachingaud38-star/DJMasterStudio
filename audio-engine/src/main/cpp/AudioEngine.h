#pragma once

#include <atomic>
#include <cstdint>
#include <memory>

#include <oboe/Oboe.h>

#include "DeckEngine.h"
#include "MasterFx.h"
#include "MixRecorder.h"

class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    bool start();
    void stop();

    int32_t getSampleRate() const;
    int32_t getFramesPerBurst() const;
    int32_t getAudioApi() const; // 1 = AAudio, 2 = OpenSL ES, 0 = Stopped

    void loadDeckPcm(int32_t deckIndex, const float* interleavedStereo, int32_t frameCount);
    void setDeckPlaying(int32_t deckIndex, bool playing);
    bool isDeckPlaying(int32_t deckIndex) const;
    void setDeckVolume(int32_t deckIndex, float volume);
    void setDeckGain(int32_t deckIndex, float gainLinear);
    void setDeckEq(int32_t deckIndex, float lowDb, float midDb, float highDb);
    void setDeckPlaybackRate(int32_t deckIndex, double rate);
    void seekDeck(int32_t deckIndex, double frame);
    void setDeckCue(int32_t deckIndex, double frame);
    void jumpToDeckCue(int32_t deckIndex);
    double getDeckPositionFrames(int32_t deckIndex) const;
    int64_t getDeckTotalFrames(int32_t deckIndex) const;

    void setCrossfader(float value);
    void setMasterVolume(float value);
    void setMasterFilter(float value);
    void setMasterEcho(float mix, float timeSec, float feedback);
    void setMasterReverb(float mix);

    void setRecording(bool enabled);
    bool isRecording() const;
    int32_t readRecordedFrames(float* outInterleaved, int32_t maxFrames);

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override;

    void onErrorAfterClose(
        oboe::AudioStream* audioStream,
        oboe::Result error
    ) override;

private:
    DeckEngine decks_[2];
    MasterFxProcessor masterFx_;
    MixRecorder recorder_;
    std::shared_ptr<oboe::AudioStream> stream_;

    std::atomic<int32_t> sampleRate_{48000};
    std::atomic<int32_t> framesPerBurst_{192};
    std::atomic<int32_t> audioApi_{0};
    std::atomic<float> crossfader_{0.0f};   // -1.0 (A) to +1.0 (B)
    std::atomic<float> masterVolume_{0.85f};
    std::atomic<bool> isRunning_{false};

    bool openStream();
    static inline float softLimit(float x);
};