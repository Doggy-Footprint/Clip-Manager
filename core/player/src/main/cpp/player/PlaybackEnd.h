#pragma once

#include <cstdint>
#include <limits>
#include <mutex>
#include <optional>

#include "SeekController.h"

namespace clip {

class PlaybackEnd {
public:
    static constexpr double kNoSamples = -std::numeric_limits<double>::infinity();

    explicit PlaybackEnd(bool hasAudio) : hasAudio_(hasAudio) {}

    void videoEnded(uint64_t generation) {
        std::lock_guard<std::mutex> lock(mutex_);
        videoGeneration_ = generation;
    }

    void audioEnded(uint64_t generation, double lastSampleEndSeconds) {
        std::lock_guard<std::mutex> lock(mutex_);
        audioGeneration_ = generation;
        audioEndSeconds_ = lastSampleEndSeconds;
    }

    bool ended(uint64_t latestGeneration, double clockSeconds) const {
        std::lock_guard<std::mutex> lock(mutex_);
        if (videoGeneration_ != latestGeneration) return false;
        return !hasAudio_ || (audioGeneration_ == latestGeneration && clockSeconds >= audioEndSeconds_);
    }

    uint64_t restore(SeekController &seeks, int64_t renderedMs, int64_t endMs, double clockSeconds) {
        uint64_t before = seeks.generation();
        if (!ended(before, clockSeconds)) return seeks.requestRestore(renderedMs);
        uint64_t generation = seeks.requestRestore(endMs);
        if (generation == before + 1) {
            std::lock_guard<std::mutex> lock(mutex_);
            videoGeneration_ = generation;
            audioGeneration_ = generation;
            audioEndSeconds_ = kNoSamples;
        }
        return generation;
    }

private:
    mutable std::mutex mutex_;
    bool hasAudio_;
    std::optional<uint64_t> videoGeneration_;
    std::optional<uint64_t> audioGeneration_;
    double audioEndSeconds_ = kNoSamples;
};

}
