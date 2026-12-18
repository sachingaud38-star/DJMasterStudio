#pragma once

#include <atomic>
#include <cmath>
#include <cstdint>
#include <vector>

class DeckEngine {
public:
    struct PcmBuffer {
        std::vector<float> interleaved;
        int64_t frameCount = 0;
    };

    DeckEngine() = default;

    ~DeckEngine() {
        delete activeBuffer_.exchange(nullptr, std::memory_order_acq_rel);
        for (PcmBuffer* old : retiredBuffers_) {
            delete old;
        }
        retiredBuffers_.clear();
    }

    // Called from non-RT worker thread after MediaCodec decoding
    void loadPcm(const float* samples, int64_t frameCount) {
        if (!samples || frameCount <= 0) return;

        auto* next = new PcmBuffer();
        next->frameCount = frameCount;
        next->interleaved.assign(samples, samples + (frameCount * 2));

        playing_.store(false, std::memory_order_release);
        positionFrames_.store(0.0, std::memory_order_release);
        cueFrame_.store(0.0, std::memory_order_release);

        PcmBuffer* prev = activeBuffer_.exchange(next, std::memory_order_acq_rel);
        if (prev) {
            retiredBuffers_.push_back(prev);
        }
        // Keep only the most recent retired buffer briefly to prevent RT race
        while (retiredBuffers_.size() > 2) {
            delete retiredBuffers_.front();
            retiredBuffers_.erase(retiredBuffers_.begin());
        }
    }

    void setPlaying(bool playing) {
        if (getTotalFrames() <= 0) {
            playing_.store(false, std::memory_order_release);
            return;
        }
        playing_.store(playing, std::memory_order_release);
    }

    bool isPlaying() const {
        return playing_.load(std::memory_order_acquire);
    }

    void setVolume(float volume) {
        float clamped = volume < 0.0f ? 0.0f : (volume > 1.5f ? 1.5f : volume);
        targetVolume_.store(clamped, std::memory_order_release);
    }

    void setPlaybackRate(double rate) {
        double clamped = rate < -4.0 ? -4.0 : (rate > 4.0 ? 4.0 : rate);
        playbackRate_.store(clamped, std::memory_order_release);
    }

    void seekToFrame(double frame) {
        int64_t total = getTotalFrames();
        if (total <= 0) {
            positionFrames_.store(0.0, std::memory_order_release);
            return;
        }
        double clamped = frame < 0.0 ? 0.0 : (frame >= static_cast<double>(total) ? static_cast<double>(total - 1) : frame);
        positionFrames_.store(clamped, std::memory_order_release);
    }

    void setCueFrame(double frame) {
        int64_t total = getTotalFrames();
        if (total <= 0) return;
        double clamped = frame < 0.0 ? 0.0 : (frame >= static_cast<double>(total) ? static_cast<double>(total - 1) : frame);
        cueFrame_.store(clamped, std::memory_order_release);
    }

    void jumpToCue() {
        playing_.store(false, std::memory_order_release);
        positionFrames_.store(cueFrame_.load(std::memory_order_acquire), std::memory_order_release);
    }

    double getPositionFrames() const {
        return positionFrames_.load(std::memory_order_acquire);
    }

    int64_t getTotalFrames() const {
        const PcmBuffer* buf = activeBuffer_.load(std::memory_order_acquire);
        return buf ? buf->frameCount : 0;
    }

    // Called ONLY on high-priority real-time audio thread (zero locks, zero allocs)
    void renderFrame(float& outL, float& outR) {
        // Smooth volume ramp to prevent clicks/zipper noise
        const float target = targetVolume_.load(std::memory_order_relaxed);
        currentVolume_ += (target - currentVolume_) * 0.005f;

        if (!playing_.load(std::memory_order_relaxed)) {
            outL = 0.0f;
            outR = 0.0f;
            return;
        }

        const PcmBuffer* buf = activeBuffer_.load(std::memory_order_acquire);
        if (!buf || buf->frameCount < 2) {
            outL = 0.0f;
            outR = 0.0f;
            playing_.store(false, std::memory_order_release);
            return;
        }

        double pos = positionFrames_.load(std::memory_order_relaxed);
        const double maxPos = static_cast<double>(buf->frameCount - 1);

        if (pos < 0.0 || pos >= maxPos) {
            outL = 0.0f;
            outR = 0.0f;
            playing_.store(false, std::memory_order_release);
            positionFrames_.store(pos < 0.0 ? 0.0 : maxPos, std::memory_order_release);
            return;
        }

        const int64_t idx0 = static_cast<int64_t>(pos);
        const int64_t idx1 = idx0 + 1 < buf->frameCount ? idx0 + 1 : idx0;
        const float frac = static_cast<float>(pos - static_cast<double>(idx0));

        const float* data = buf->interleaved.data();
        const float l0 = data[idx0 * 2];
        const float r0 = data[idx0 * 2 + 1];
        const float l1 = data[idx1 * 2];
        const float r1 = data[idx1 * 2 + 1];

        outL = (l0 + (l1 - l0) * frac) * currentVolume_;
        outR = (r0 + (r1 - r0) * frac) * currentVolume_;

        pos += playbackRate_.load(std::memory_order_relaxed);
        positionFrames_.store(pos, std::memory_order_relaxed);
    }

private:
    std::atomic<PcmBuffer*> activeBuffer_{nullptr};
    std::vector<PcmBuffer*> retiredBuffers_;

    std::atomic<bool> playing_{false};
    std::atomic<double> positionFrames_{0.0};
    std::atomic<double> cueFrame_{0.0};
    std::atomic<float> targetVolume_{0.9f};
    std::atomic<double> playbackRate_{1.0};

    float currentVolume_{0.9f};
};