#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <vector>

#include "BiquadFilter.h"

struct PcmBuffer {
    std::vector<float> samples; // interleaved stereo: L, R, L, R...
    int64_t frameCount = 0;
};

class DeckEngine {
public:
    void loadPcm(const float* interleavedStereo, int32_t frameCount) {
        if (!interleavedStereo || frameCount <= 0) return;

        auto next = std::make_shared<PcmBuffer>();
        next->frameCount = static_cast<int64_t>(frameCount);
        next->samples.assign(
            interleavedStereo,
            interleavedStereo + (next->frameCount * 2)
        );

        std::atomic_store(&buffer_, std::const_pointer_cast<const PcmBuffer>(next));
        playing_.store(false, std::memory_order_relaxed);
        positionFrames_.store(0.0, std::memory_order_relaxed);
        cueFrames_.store(0.0, std::memory_order_relaxed);
        totalFrames_.store(next->frameCount, std::memory_order_relaxed);
        lowEq_.reset();
        midEq_.reset();
        highEq_.reset();
    }

    void setPlaying(bool playing) {
        playing_.store(playing, std::memory_order_relaxed);
    }

    bool isPlaying() const {
        return playing_.load(std::memory_order_relaxed);
    }

    void setVolume(float volume) {
        targetVolume_.store(std::clamp(volume, 0.0f, 1.0f), std::memory_order_relaxed);
    }

    void setGain(float gainLinear) {
        gain_.store(std::clamp(gainLinear, 0.0f, 2.0f), std::memory_order_relaxed);
    }

    void setEq(float sampleRate, float lowDb, float midDb, float highDb) {
        const float sr = (sampleRate > 0.0f) ? sampleRate : 48000.0f;
        lowEq_.setLowShelf(sr, 200.0f, std::clamp(lowDb, -18.0f, 12.0f));
        midEq_.setPeaking(sr, 1000.0f, std::clamp(midDb, -18.0f, 12.0f), 0.75f);
        highEq_.setHighShelf(sr, 4000.0f, std::clamp(highDb, -18.0f, 12.0f));
    }

    void setPlaybackRate(double rate) {
        playbackRate_.store(std::clamp(rate, 0.5, 1.5), std::memory_order_relaxed);
    }

    void seek(double frame) {
        const int64_t total = totalFrames_.load(std::memory_order_relaxed);
        const double maxF = (total > 0) ? static_cast<double>(total - 1) : 0.0;
        positionFrames_.store(std::clamp(frame, 0.0, maxF), std::memory_order_relaxed);
    }

    void setCue(double frame) {
        const int64_t total = totalFrames_.load(std::memory_order_relaxed);
        const double maxF = (total > 0) ? static_cast<double>(total - 1) : 0.0;
        cueFrames_.store(std::clamp(frame, 0.0, maxF), std::memory_order_relaxed);
    }

    void jumpToCue() {
        positionFrames_.store(cueFrames_.load(std::memory_order_relaxed), std::memory_order_relaxed);
    }

    double getPositionFrames() const {
        return positionFrames_.load(std::memory_order_relaxed);
    }

    int64_t getTotalFrames() const {
        return totalFrames_.load(std::memory_order_relaxed);
    }

    inline void nextStereoFrame(float& outLeft, float& outRight) {
        outLeft = 0.0f;
        outRight = 0.0f;

        if (!playing_.load(std::memory_order_relaxed)) {
            return;
        }

        const auto buf = std::atomic_load(&buffer_);
        if (!buf || buf->frameCount <= 1) {
            playing_.store(false, std::memory_order_relaxed);
            return;
        }

        double pos = positionFrames_.load(std::memory_order_relaxed);
        const int64_t maxIdx = buf->frameCount - 1;
        if (pos >= static_cast<double>(maxIdx)) {
            playing_.store(false, std::memory_order_relaxed);
            positionFrames_.store(static_cast<double>(maxIdx), std::memory_order_relaxed);
            return;
        }

        const int64_t i0 = static_cast<int64_t>(pos);
        const int64_t i1 = std::min(i0 + 1, maxIdx);
        const float frac = static_cast<float>(pos - static_cast<double>(i0));

        const float* data = buf->samples.data();
        float l = data[i0 * 2] + (data[i1 * 2] - data[i0 * 2]) * frac;
        float r = data[i0 * 2 + 1] + (data[i1 * 2 + 1] - data[i0 * 2 + 1]) * frac;

        // Gain trim -> 3-Band EQ -> Smoothed Volume
        const float gain = gain_.load(std::memory_order_relaxed);
        l *= gain;
        r *= gain;

        lowEq_.processStereo(l, r);
        midEq_.processStereo(l, r);
        highEq_.processStereo(l, r);

        const float targetVol = targetVolume_.load(std::memory_order_relaxed);
        smoothedVolume_ += (targetVol - smoothedVolume_) * 0.004f;

        outLeft = l * smoothedVolume_;
        outRight = r * smoothedVolume_;

        positionFrames_.store(pos + playbackRate_.load(std::memory_order_relaxed), std::memory_order_relaxed);
    }

private:
    std::shared_ptr<const PcmBuffer> buffer_;
    std::atomic<bool> playing_{false};
    std::atomic<double> positionFrames_{0.0};
    std::atomic<double> cueFrames_{0.0};
    std::atomic<int64_t> totalFrames_{0};
    std::atomic<double> playbackRate_{1.0};
    std::atomic<float> targetVolume_{0.85f};
    std::atomic<float> gain_{1.0f};
    float smoothedVolume_ = 0.85f;

    StereoBiquadFilter lowEq_;
    StereoBiquadFilter midEq_;
    StereoBiquadFilter highEq_;
};