#pragma once

#include <chrono>
#include <cstdint>
#include <optional>

#include "FramePacer.h"
#include "Playback.h"
#include "SeekLanding.h"

namespace clip {

enum class FrameFate { Hold, Land, Show, Drop };

enum class VideoDecoderKind { Hardware, Software };

struct LandingWork {
    int inputsQueued = 0;
    int outputsDequeued = 0;
    int outputsUnrendered = 0;
    int maxInFlight = 0;
    int inputTimeouts = 0;
    int outputTimeouts = 0;
    std::chrono::steady_clock::duration inputWait{};
    std::chrono::steady_clock::duration outputWait{};
    std::chrono::steady_clock::duration flush{};
    int framesDecoded = 0;
    int framesHeld = 0;
    int disposableSkipped = 0;
};

class FramePresenter {
public:
    FramePresenter(Playback &playback, int64_t videoEndMs)
        : playback_(playback),
          videoEndMs_(videoEndMs),
          pacer_(playback.clock, playback.seeks, playback.running, playback.playing) {}

    bool isStale(uint64_t generation) const { return playback_.seeks.isStale(generation); }

    bool abandoned(uint64_t generation) const {
        return !playback_.running || playback_.surfaceChanged || isStale(generation);
    }

    bool awaitFrameDemand(uint64_t generation);

    bool landingPending() const { return playback_.seeks.landingPending(); }

    bool isLanding(uint64_t generation) const { return generation == landingGeneration_; }

    void beginLanding(uint64_t generation);

    bool neverDraws(double positionSeconds) const { return landing_.neverDraws(positionSeconds); }

    FrameFate fate(double positionSeconds, uint64_t generation);

    void hold(uint64_t generation) { playback_.seeks.markLandingProgress(generation); }

    void land(double positionSeconds, uint64_t generation, VideoDecoderKind decoder);

    void show(double positionSeconds, uint64_t generation);

    std::optional<double> takeHeldAtEnd() { return landing_.endOfStream(); }

    void videoEnded(uint64_t generation);

    LandingWork &work() { return work_; }

private:
    void logLanding(uint64_t generation, VideoDecoderKind decoder) const;

    Playback &playback_;
    int64_t videoEndMs_;
    FramePacer pacer_;
    SeekLanding landing_{SeekMode::Exact, 0, 0};
    uint64_t landingGeneration_ = 0;
    LandingWork work_;
};

}
