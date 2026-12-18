#include "AudioEngine.h"

#include <android/log.h>
#include <cmath>

namespace {
constexpr char kLogTag[] = "DjAudioEngine";
constexpr float kHalfPi = 1.57079632679f;
}

AudioEngine::AudioEngine() = default;

AudioEngine::~AudioEngine() {
    stop();
}

bool AudioEngine::start() {
    if (running_.load(std::memory_order_acquire) && stream_) {
        return true;
    }

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
           ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
           ->setSharingMode(oboe::SharingMode::Shared)
           ->setFormat(oboe::AudioFormat::Float)
           ->setChannelCount(oboe::ChannelCount::Stereo)
           ->setDataCallback(this)
           ->setErrorCallback(this);

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK || !stream_) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "openStream failed: %s", oboe::convertToText(result));
        running_.store(false, std::memory_order_release);
        return false;
    }

    sampleRate_.store(stream_->getSampleRate(), std::memory_order_release);
    framesPerBurst_.store(stream_->getFramesPerBurst(), std::memory_order_release);
    audioApi_.store(stream_->getAudioApi() == oboe::AudioApi::AAudio ? 1 : 2, std::memory_order_release);

    result = stream_->requestStart();
    if (result != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "requestStart failed: %s", oboe::convertToText(result));
        stream_->close();
        stream_.reset();
        running_.store(false, std::memory_order_release);
        return false;
    }

    running_.store(true, std::memory_order_release);
    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "Started Oboe stream: %d Hz, burst=%d, api=%s",
        getSampleRate(),
        getFramesPerBurst(),
        getAudioApi() == 1 ? "AAudio" : "OpenSLES"
    );
    return true;
}

void AudioEngine::stop() {
    running_.store(false, std::memory_order_release);
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

void AudioEngine::setCrossfader(float value) {
    float clamped = value < 0.0f ? 0.0f : (value > 1.0f ? 1.0f : value);
    targetCrossfader_.store(clamped, std::memory_order_release);
}

void AudioEngine::setMasterVolume(float value) {
    float clamped = value < 0.0f ? 0.0f : (value > 1.5f ? 1.5f : value);
    targetMasterVolume_.store(clamped, std::memory_order_release);
}

inline float AudioEngine::softLimit(float x) {
    // Transparent below 0.9, smooth soft saturation above 0.9 to prevent digital clipping
    const float absX = std::fabs(x);
    if (absX <= 0.9f) return x;
    return std::tanh(x) * 0.98f;
}

oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream* /*audioStream*/,
    void* audioData,
    int32_t numFrames
) {
    auto* out = static_cast<float*>(audioData);
    const float targetXf = targetCrossfader_.load(std::memory_order_relaxed);
    const float targetMaster = targetMasterVolume_.load(std::memory_order_relaxed);

    for (int32_t i = 0; i < numFrames; ++i) {
        currentCrossfader_ += (targetXf - currentCrossfader_) * 0.005f;
        currentMasterVolume_ += (targetMaster - currentMasterVolume_) * 0.005f;

        // Constant-power crossfader curve
        const float gainA = std::cos(currentCrossfader_ * kHalfPi);
        const float gainB = std::sin(currentCrossfader_ * kHalfPi);

        float aL = 0.0f, aR = 0.0f;
        float bL = 0.0f, bR = 0.0f;
        deckA_.renderFrame(aL, aR);
        deckB_.renderFrame(bL, bR);

        const float mixL = (aL * gainA + bL * gainB) * currentMasterVolume_;
        const float mixR = (aR * gainA + bR * gainB) * currentMasterVolume_;

        out[i * 2] = softLimit(mixL);
        out[i * 2 + 1] = softLimit(mixR);
    }

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(
    oboe::AudioStream* /*audioStream*/,
    oboe::Result error
) {
    __android_log_print(ANDROID_LOG_WARN, kLogTag, "Stream disconnected: %s", oboe::convertToText(error));
    if (error == oboe::Result::ErrorDisconnected && running_.load(std::memory_order_acquire)) {
        stream_.reset();
        running_.store(false, std::memory_order_release);
        start();
    }
}