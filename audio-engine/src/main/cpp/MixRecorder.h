#pragma once

#include <atomic>
#include <cstdint>
#include <vector>

class MixRecorder {
public:
    explicit MixRecorder(int32_t capacityFrames = 192000)
        : capacityFrames_(capacityFrames > 1024 ? capacityFrames : 192000),
          buffer_(static_cast<size_t>(capacityFrames_) * 2, 0.0f) {}

    void setRecording(bool enabled) {
        if (enabled) {
            if (!recording_.load(std::memory_order_acquire)) {
                readIdx_.store(0, std::memory_order_relaxed);
                writeIdx_.store(0, std::memory_order_relaxed);
                recording_.store(true, std::memory_order_release);
            }
        } else {
            recording_.store(false, std::memory_order_release);
        }
    }

    bool isRecording() const {
        return recording_.load(std::memory_order_acquire);
    }

    inline void pushFrame(float left, float right) {
        if (!recording_.load(std::memory_order_acquire)) return;

        const int32_t w = writeIdx_.load(std::memory_order_relaxed);
        const int32_t r = readIdx_.load(std::memory_order_acquire);
        int32_t nextW = w + 1;
        if (nextW >= capacityFrames_) nextW = 0;

        if (nextW == r) {
            // Buffer full: drop sample rather than blocking audio thread
            return;
        }

        const size_t base = static_cast<size_t>(w) * 2;
        buffer_[base] = left;
        buffer_[base + 1] = right;
        writeIdx_.store(nextW, std::memory_order_release);
    }

    int32_t readInterleaved(float* outInterleaved, int32_t maxFrames) {
        if (!outInterleaved || maxFrames <= 0) return 0;

        int32_t r = readIdx_.load(std::memory_order_relaxed);
        const int32_t w = writeIdx_.load(std::memory_order_acquire);

        int32_t available = w - r;
        if (available < 0) available += capacityFrames_;
        if (available == 0) return 0;

        const int32_t toRead = available < maxFrames ? available : maxFrames;
        for (int32_t i = 0; i < toRead; ++i) {
            const size_t src = static_cast<size_t>(r) * 2;
            const size_t dst = static_cast<size_t>(i) * 2;
            outInterleaved[dst] = buffer_[src];
            outInterleaved[dst + 1] = buffer_[src + 1];
            if (++r >= capacityFrames_) r = 0;
        }

        readIdx_.store(r, std::memory_order_release);
        return toRead;
    }

private:
    const int32_t capacityFrames_;
    std::vector<float> buffer_;
    std::atomic<int32_t> writeIdx_{0};
    std::atomic<int32_t> readIdx_{0};
    std::atomic<bool> recording_{false};
};