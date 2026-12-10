#include "FramePresenter.h"

#include <string>

#include "PlayerLog.h"

namespace clip {

namespace {

double millis(std::chrono::steady_clock::duration duration) {
    return std::chrono::duration<double, std::milli>(duration).count();
}

std::string wholeMillisOrUnknown(std::optional<std::chrono::steady_clock::duration> duration) {
    if (!duration.has_value()) return "unknown";
    return std::to_string(std::chrono::duration_cast<std::chrono::milliseconds>(*duration).count());
}

}

bool FramePresenter::awaitFrameDemand(uint64_t generation) {
    playback_.wake.wait([&] { return abandoned(generation) || playback_.playing || playback_.pendingImmediateFrame; });
    return !abandoned(generation);
}

void FramePresenter::beginLanding(uint64_t generation) {
    SeekRequest request = playback_.seeks.latest();
    landing_ = SeekLanding(request.mode, request.positionMs, videoEndMs_);
    landingGeneration_ = generation;
    work_ = LandingWork{};
    playback_.seeks.markLandingProgress(generation);
}

FrameFate FramePresenter::fate(double positionSeconds, uint64_t generation) {
    if (playback_.pendingImmediateFrame) {
        return landing_.offer(positionSeconds) == FrameLanding::Hold ? FrameFate::Hold : FrameFate::Land;
    }
    return pacer_.waitFor(positionSeconds, generation) ? FrameFate::Show : FrameFate::Drop;
}

void FramePresenter::land(double positionSeconds, uint64_t generation, VideoDecoderKind decoder) {
    playback_.clock.set(positionSeconds);
    playback_.positionMs = static_cast<int64_t>(positionSeconds * 1000);
    playback_.seeks.markRendered(generation);
    playback_.pendingImmediateFrame = false;
    playback_.wake.notify();
    logLanding(generation, decoder);
}

void FramePresenter::show(double positionSeconds, uint64_t generation) {
    playback_.positionMs = static_cast<int64_t>(positionSeconds * 1000);
    playback_.seeks.markRendered(generation);
}

void FramePresenter::videoEnded(uint64_t generation) {
    if (!isStale(generation)) playback_.end->videoEnded(generation);
}

void FramePresenter::logLanding(uint64_t generation, VideoDecoderKind decoder) const {
    std::string latencyMs = wholeMillisOrUnknown(playback_.seeks.sinceTaken(generation));
    auto landed = static_cast<unsigned long long>(generation);
    auto positionMs = static_cast<long long>(playback_.positionMs.load());
    const LandingWork &work = work_;
    if (decoder == VideoDecoderKind::Hardware) {
        LOGI("first frame after seek generation=%llu latency_ms=%s position_ms=%lld decoder=hw flush_ms=%.1f "
             "inputs_queued=%d outputs_unrendered=%d max_in_flight=%d input_timeouts=%d output_timeouts=%d "
             "input_wait_ms=%.1f output_wait_ms=%.1f disposable_skipped=%d",
             landed, latencyMs.c_str(), positionMs, millis(work.flush), work.inputsQueued, work.outputsUnrendered,
             work.maxInFlight, work.inputTimeouts, work.outputTimeouts, millis(work.inputWait),
             millis(work.outputWait), work.disposableSkipped);
    } else {
        LOGI("first frame after seek generation=%llu latency_ms=%s position_ms=%lld decoder=sw flush_ms=%.1f "
             "frames_decoded=%d frames_held=%d disposable_skipped=%d",
             landed, latencyMs.c_str(), positionMs, millis(work.flush), work.framesDecoded, work.framesHeld,
             work.disposableSkipped);
    }
}

}
