#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <vector>

class MasterFxProcessor {
public:
    void prepare(int sampleRate) {
        sampleRate_ = sampleRate > 0 ? sampleRate : 48000;
        const size_t maxDelay = static_cast<size_t>(sampleRate_ * 1.5f);
        delayL_.assign(maxDelay, 0.0f);
        delayR_.assign(maxDelay, 0.0f);
        delayPos_ = 0;

        // 4 prime-length reverb comb buffers (~29–43 ms at 48kHz)
        const int combMs[4] = {29, 34, 39, 43};
        for (int c = 0; c < 4; ++c) {
            const size_t len = static_cast<size_t>((sampleRate_ * combMs[c]) / 1000);
            combL_[c].assign(std::max<size_t>(len, 64), 0.0f);
            combR_[c].assign(std::max<size_t>(len + 23, 64), 0.0f);
            combIdx_[c] = 0;
        }
        lpL_ = lpR_ = 0.0f;
        hpL_ = hpR_ = 0.0f;
    }

    void setFilter(float value) { filter_.store(std::clamp(value, -1.0f, 1.0f), std::memory_order_relaxed); }
    void setEcho(float mix, float timeSec, float feedback) {
        echoMix_.store(std::clamp(mix, 0.0f, 1.0f), std::memory_order_relaxed);
        echoTimeSec_.store(std::clamp(timeSec, 0.05f, 1.2f), std::memory_order_relaxed);
        echoFeedback_.store(std::clamp(feedback, 0.0f, 0.85f), std::memory_order_relaxed);
    }
    void setReverb(float mix) { reverbMix_.store(std::clamp(mix, 0.0f, 1.0f), std::memory_order_relaxed); }

    void processFrame(float& l, float& r) {
        // 1. DJ Bipolar Filter (LPF < 0 < HPF)
        const float f = filter_.load(std::memory_order_relaxed);
        if (f < -0.02f) {
            const float norm = 1.0f + f; // 0 (dark) -> 1 (open)
            const float cutoff = 220.0f * std::pow(90.0f, norm);
            const float a = std::clamp(1.0f - std::exp(-6.2831853f * cutoff / sampleRate_), 0.01f, 0.99f);
            lpL_ += a * (l - lpL_);
            lpR_ += a * (r - lpR_);
            l = lpL_;
            r = lpR_;
        } else if (f > 0.02f) {
            const float cutoff = 30.0f * std::pow(220.0f, f);
            const float a = std::clamp(1.0f - std::exp(-6.2831853f * cutoff / sampleRate_), 0.01f, 0.99f);
            hpL_ += a * (l - hpL_);
            hpR_ += a * (r - hpR_);
            l -= hpL_;
            r -= hpR_;
        }

        // 2. Stereo Echo / Delay
        const float eMix = echoMix_.load(std::memory_order_relaxed);
        if (!delayL_.empty()) {
            const size_t dSize = delayL_.size();
            const size_t offset = std::clamp<size_t>(
                static_cast<size_t>(echoTimeSec_.load(std::memory_order_relaxed) * sampleRate_),
                1, dSize - 1
            );
            const size_t readPos = (delayPos_ + dSize - offset) % dSize;
            const float dL = delayL_[readPos];
            const float dR = delayR_[readPos];
            const float fb = echoFeedback_.load(std::memory_order_relaxed);
            delayL_[delayPos_] = l + dL * fb;
            delayR_[delayPos_] = r + dR * fb;
            delayPos_ = (delayPos_ + 1) % dSize;
            if (eMix > 0.001f) {
                l = l * (1.0f - eMix * 0.4f) + dL * eMix;
                r = r * (1.0f - eMix * 0.4f) + dR * eMix;
            }
        }

        // 3. Lush 4-Comb Stereo Reverb
        const float rMix = reverbMix_.load(std::memory_order_relaxed);
        if (rMix > 0.001f) {
            float revL = 0.0f, revR = 0.0f;
            for (int c = 0; c < 4; ++c) {
                const size_t idx = combIdx_[c];
                const float outL = combL_[c][idx];
                const float outR = combR_[c][idx % combR_[c].size()];
                combL_[c][idx] = l + outL * 0.72f;
                combR_[c][idx % combR_[c].size()] = r + outR * 0.72f;
                combIdx_[c] = (idx + 1) % combL_[c].size();
                revL += outL;
                revR += outR;
            }
            l += (revL * 0.25f) * rMix;
            r += (revR * 0.25f) * rMix;
        }
    }

private:
    int sampleRate_ = 48000;
    std::atomic<float> filter_{0.0f};
    std::atomic<float> echoMix_{0.0f};
    std::atomic<float> echoTimeSec_{0.35f};
    std::atomic<float> echoFeedback_{0.4f};
    std::atomic<float> reverbMix_{0.0f};

    float lpL_ = 0.0f, lpR_ = 0.0f, hpL_ = 0.0f, hpR_ = 0.0f;
    std::vector<float> delayL_, delayR_;
    size_t delayPos_ = 0;
    std::vector<float> combL_[4], combR_[4];
    size_t combIdx_[4] = {0, 0, 0, 0};
};