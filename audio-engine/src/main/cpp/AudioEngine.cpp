#include "AudioEngine.h"

#include <algorithm>
#include <cmath>

namespace {
constexpr float kHalfPi = 1.5707963267948966f;
constexpr int32_t kNumDecks = 2;

inline bool isValidDeck(int32_t deckIndex) {
    return deckIndex >= 0 && deckIndex < kNumDecks;
}
} // namespace

bool AudioEngine::start() {
    if (isRunning_.load(std::memory_order_relaxed) && stream_) {
        return true;
    }
    return openStream();
}

void AudioEngine::stop() {
    isRunning_.store(false, std::memory_order_relaxed);
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
    audioApi_.store(0, std::memory_order_relaxed);
}

bool AudioEngine::openStream() {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Shared)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    std::shared_ptr<oboe::AudioStream> newStream;
    const oboe::Result openResult = builder.openStream(newStream);
    if (openResult != oboe::Result::OK || !newStream) {
        audioApi_.store(0, std::memory_order_relaxed);
        return false;
    }

    const int32_t sr = newStream->getSampleRate();
    sampleRate_.store(sr, std::memory_order_relaxed);
    framesPerBurst_.store(newStream->getFramesPerBurst(), std::memory_order_relaxed);
    masterFx_.prepare(sr);

    const auto api = newStream->getAudioApi();
    audioApi_.store(
        api == oboe::AudioApi::AAudio ? 1 : (api == oboe::AudioApi::OpenSLES ? 2 : 0),
        std::memory_order_relaxed
    );

    const oboe::Result startResult = newStream->requestStart();
    if (startResult != oboe::Result::OK) {
        newStream->close();
        audioApi_.store(0, std::memory_order_relaxed);
        return false;
    }

    stream_ = std::move(newStream);
    isRunning_.store(true, std::memory_order_relaxed);
    return true;
}

int32_t AudioEngine::getSampleRate() const { return sampleRate_.load(std::memory_order_relaxed); }
int32_t AudioEngine::getFramesPerBurst() const { return framesPerBurst_.load(std::memory_order_relaxed); }
int32_t AudioEngine::getAudioApi() const { return audioApi_.load(std::memory_order_relaxed); }

void AudioEngine::loadDeckPcm(int32_t deckIndex, const float* interleavedStereo, int32_t frameCount) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].loadPcm(interleavedStereo, frameCount);
}

void AudioEngine::setDeckPlaying(int32_t deckIndex, bool playing) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].setPlaying(playing);
}

bool AudioEngine::isDeckPlaying(int32_t deckIndex) const {
    if (!isValidDeck(deckIndex)) return false;
    return decks_[deckIndex].isPlaying();
}

void AudioEngine::setDeckVolume(int32_t deckIndex, float volume) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].setVolume(volume);
}

void AudioEngine::setDeckGain(int32_t deckIndex, float gainLinear) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].setGain(gainLinear);
}

void AudioEngine::setDeckEq(int32_t deckIndex, float lowDb, float midDb, float highDb) {
    if (!isValidDeck(deckIndex)) return;
    const float sr = static_cast<float>(sampleRate_.load(std::memory_order_relaxed));
    decks_[deckIndex].setEq(sr, lowDb, midDb, highDb);
}

void AudioEngine::setDeckPlaybackRate(int32_t deckIndex, double rate) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].setPlaybackRate(rate);
}

void AudioEngine::seekDeck(int32_t deckIndex, double frame) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].seek(frame);
}

void AudioEngine::setDeckCue(int32_t deckIndex, double frame) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].setCue(frame);
}

void AudioEngine::jumpToDeckCue(int32_t deckIndex) {
    if (!isValidDeck(deckIndex)) return;
    decks_[deckIndex].jumpToCue();
}

double AudioEngine::getDeckPositionFrames(int32_t deckIndex) const {
    if (!isValidDeck(deckIndex)) return 0.0;
    return decks_[deckIndex].getPositionFrames();
}

int64_t AudioEngine::getDeckTotalFrames(int32_t deckIndex) const {
    if (!isValidDeck(deckIndex)) return 0;
    return decks_[deckIndex].getTotalFrames();
}

void AudioEngine::setCrossfader(float value) {
    crossfader_.store(std::clamp(value, -1.0f, 1.0f), std::memory_order_relaxed);
}

void AudioEngine::setMasterVolume(float value) {
    masterVolume_.store(std::clamp(value, 0.0f, 1.0f), std::memory_order_relaxed);
}

void AudioEngine::setMasterFilter(float value) {
    masterFx_.setFilter(value);
}

void AudioEngine::setMasterEcho(float mix, float timeSec, float feedback) {
    masterFx_.setEcho(mix, timeSec, feedback);
}

void AudioEngine::setMasterReverb(float mix) {
    masterFx_.setReverb(mix);
}
void AudioEngine::setRecording(bool enabled) {
    recorder_.setRecording(enabled);
}

bool AudioEngine::isRecording() const {
    return recorder_.isRecording();
}

int32_t AudioEngine::readRecordedFrames(float* outInterleaved, int32_t maxFrames) {
    return recorder_.readInterleaved(outInterleaved, maxFrames);
}
oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream* /*audioStream*/,
    void* audioData,
    int32_t numFrames
) {
    auto* out = static_cast<float*>(audioData);
    const float xf = crossfader_.load(std::memory_order_relaxed);
    const float t = (xf + 1.0f) * 0.5f;
    const float gainA = std::cos(t * kHalfPi);
    const float gainB = std::sin(t * kHalfPi);
    const float master = masterVolume_.load(std::memory_order_relaxed);

    for (int32_t i = 0; i < numFrames; ++i) {
        float aL = 0.0f, aR = 0.0f;
        float bL = 0.0f, bR = 0.0f;
        decks_[0].nextStereoFrame(aL, aR);
        decks_[1].nextStereoFrame(bL, bR);

        float mixL = (aL * gainA + bL * gainB) * master;
        float mixR = (aR * gainA + bR * gainB) * master;

        masterFx_.processFrame(mixL, mixR);

        const float outL = softLimit(mixL);
        const float outR = softLimit(mixR);
        out[i * 2] = outL;
        out[i * 2 + 1] = outR;
        recorder_.pushFrame(outL, outR);
        out[i * 2] = outL;
        out[i * 2 + 1] = outR;
        recorder_.pushFrame(outL, outR);(mixL);
        out[i * 2 + 1] = softLimit(mixR);
    }

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream* /*audioStream*/, oboe::Result error) {
    if (error == oboe::Result::ErrorDisconnected && isRunning_.load(std::memory_order_relaxed)) {
        openStream();
    }
}

inline float AudioEngine::softLimit(float x) {
    return std::tanh(x);
}