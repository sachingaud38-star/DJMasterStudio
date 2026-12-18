#pragma once

#include <oboe/Oboe.h>
#include <atomic>
#include <cstdint>
#include <memory>

#include "DeckEngine.h"

class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine() override;

    bool start();
    void stop();

    int32_t getSampleRate() const { return sampleRate_.load(std::memory_order_acquire); }
    int32_t getFramesPerBurst() const { return framesPerBurst_.load(std::memory_order_acquire); }
    bool isRunning() const { return running_.load(std::memory_order_acquire); }
    int32_t getAudioApi() const { return audioApi_.load(std::memory_order_acquire); }

    DeckEngine& getDeck(int deckIndex) { return deckIndex == 0 ? deckA_ : deckB_; }

    void setCrossfader(float value);
    void setMasterVolume(float value);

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
    static inline float softLimit(float x);

    std::shared_ptr<oboe::AudioStream> stream_;
    DeckEngine deckA_;
    DeckEngine deckB_;

    std::atomic<bool> running_{false};
    std::atomic<int32_t> sampleRate_{48000};
    std::atomic<int32_t> framesPerBurst_{256};
    std::atomic<int32_t> audioApi_{0}; // 1 = AAudio, 2 = OpenSL ES

    std::atomic<float> targetCrossfader_{0.5f}; // 0.0 = Deck A, 1.0 = Deck B
    std::atomic<float> targetMasterVolume_{0.9f};

    float currentCrossfader_{0.5f};
    float currentMasterVolume_{0.9f};
};