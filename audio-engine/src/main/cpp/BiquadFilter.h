#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>

class StereoBiquadFilter {
public:
    StereoBiquadFilter() = default;

    void reset() {
        lZ1_ = 0.0f; lZ2_ = 0.0f;
        rZ1_ = 0.0f; rZ2_ = 0.0f;
    }

    void setLowShelf(float sampleRate, float freqHz, float gainDb) {
        if (std::abs(gainDb) < 0.05f || sampleRate <= 0.0f) {
            setIdentity();
            return;
        }
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float w0 = 2.0f * kPi * std::clamp(freqHz, 20.0f, sampleRate * 0.45f) / sampleRate;
        const float cosW0 = std::cos(w0);
        const float sinW0 = std::sin(w0);
        const float alpha = sinW0 * 0.5f * std::sqrt(2.0f); // S = 1.0 -> Q ~ 0.707
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;

        const float a0 = (A + 1.0f) + (A - 1.0f) * cosW0 + twoSqrtAAlpha;
        storeCoeffs(
            (A * ((A + 1.0f) - (A - 1.0f) * cosW0 + twoSqrtAAlpha)) / a0,
            (2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW0)) / a0,
            (A * ((A + 1.0f) - (A - 1.0f) * cosW0 - twoSqrtAAlpha)) / a0,
            (-2.0f * ((A - 1.0f) + (A + 1.0f) * cosW0)) / a0,
            ((A + 1.0f) + (A - 1.0f) * cosW0 - twoSqrtAAlpha) / a0
        );
    }

    void setPeaking(float sampleRate, float freqHz, float gainDb, float q = 0.75f) {
        if (std::abs(gainDb) < 0.05f || sampleRate <= 0.0f) {
            setIdentity();
            return;
        }
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float w0 = 2.0f * kPi * std::clamp(freqHz, 40.0f, sampleRate * 0.45f) / sampleRate;
        const float cosW0 = std::cos(w0);
        const float sinW0 = std::sin(w0);
        const float alpha = sinW0 / (2.0f * std::max(0.1f, q));

        const float a0 = 1.0f + alpha / A;
        storeCoeffs(
            (1.0f + alpha * A) / a0,
            (-2.0f * cosW0) / a0,
            (1.0f - alpha * A) / a0,
            (-2.0f * cosW0) / a0,
            (1.0f - alpha / A) / a0
        );
    }

    void setHighShelf(float sampleRate, float freqHz, float gainDb) {
        if (std::abs(gainDb) < 0.05f || sampleRate <= 0.0f) {
            setIdentity();
            return;
        }
        const float A = std::pow(10.0f, gainDb / 40.0f);
        const float w0 = 2.0f * kPi * std::clamp(freqHz, 100.0f, sampleRate * 0.45f) / sampleRate;
        const float cosW0 = std::cos(w0);
        const float sinW0 = std::sin(w0);
        const float alpha = sinW0 * 0.5f * std::sqrt(2.0f);
        const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;

        const float a0 = (A + 1.0f) - (A - 1.0f) * cosW0 + twoSqrtAAlpha;
        storeCoeffs(
            (A * ((A + 1.0f) + (A - 1.0f) * cosW0 + twoSqrtAAlpha)) / a0,
            (-2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW0)) / a0,
            (A * ((A + 1.0f) + (A - 1.0f) * cosW0 - twoSqrtAAlpha)) / a0,
            (2.0f * ((A - 1.0f) - (A + 1.0f) * cosW0)) / a0,
            ((A + 1.0f) - (A - 1.0f) * cosW0 - twoSqrtAAlpha) / a0
        );
    }

    inline void processStereo(float& left, float& right) {
        const float cb0 = b0_.load(std::memory_order_relaxed);
        const float cb1 = b1_.load(std::memory_order_relaxed);
        const float cb2 = b2_.load(std::memory_order_relaxed);
        const float ca1 = a1_.load(std::memory_order_relaxed);
        const float ca2 = a2_.load(std::memory_order_relaxed);

        // Transposed Direct Form II (stable + RT-safe)
        const float outL = cb0 * left + lZ1_;
        lZ1_ = flushDenormal(cb1 * left - ca1 * outL + lZ2_);
        lZ2_ = flushDenormal(cb2 * left - ca2 * outL);

        const float outR = cb0 * right + rZ1_;
        rZ1_ = flushDenormal(cb1 * right - ca1 * outR + rZ2_);
        rZ2_ = flushDenormal(cb2 * right - ca2 * outR);

        left = outL;
        right = outR;
    }

private:
    static constexpr float kPi = 3.14159265358979323846f;

    std::atomic<float> b0_{1.0f};
    std::atomic<float> b1_{0.0f};
    std::atomic<float> b2_{0.0f};
    std::atomic<float> a1_{0.0f};
    std::atomic<float> a2_{0.0f};

    float lZ1_ = 0.0f;
    float lZ2_ = 0.0f;
    float rZ1_ = 0.0f;
    float rZ2_ = 0.0f;

    void setIdentity() {
        storeCoeffs(1.0f, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    void storeCoeffs(float b0, float b1, float b2, float a1, float a2) {
        b0_.store(b0, std::memory_order_relaxed);
        b1_.store(b1, std::memory_order_relaxed);
        b2_.store(b2, std::memory_order_relaxed);
        a1_.store(a1, std::memory_order_relaxed);
        a2_.store(a2, std::memory_order_relaxed);
    }

    static inline float flushDenormal(float x) {
        return (std::abs(x) < 1e-20f) ? 0.0f : x;
    }
};