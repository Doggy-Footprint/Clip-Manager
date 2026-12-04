#include "SeekLanding.h"

#include <cassert>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <optional>
#include <vector>

using clip::FrameLanding;
using clip::SeekLanding;
using clip::SeekMode;

namespace {

enum class Stream { Continues, Ends };

constexpr int64_t kStreamEndMs = 30'000;

std::vector<double> framesFrom(double firstSeconds, int count, double fps) {
    std::vector<double> frames;
    for (int i = 0; i < count; ++i) frames.push_back(firstSeconds + i / fps);
    return frames;
}

std::optional<double> landingFrame(SeekMode mode, int64_t targetMs, const std::vector<double> &decoded, Stream stream) {
    SeekLanding landing(mode, targetMs, kStreamEndMs);
    for (double frame : decoded) {
        if (landing.offer(frame) == FrameLanding::Draw) return frame;
    }
    return stream == Stream::Ends ? landing.endOfStream() : std::nullopt;
}

struct Frame {
    double seconds;
    bool disposable;
};

std::vector<Frame> wholeStreamWithTwoDisposableFramesInThree() {
    std::vector<Frame> frames;
    for (double seconds : framesFrom(0.0, 900, 30.0)) {
        frames.push_back({seconds, frames.size() % 3 != 0});
    }
    return frames;
}

struct SkippingLanding {
    std::optional<double> frame;
    int decoded = 0;
};

SkippingLanding landSkippingDisposable(SeekMode mode, int64_t targetMs, const std::vector<Frame> &frames) {
    SeekLanding landing(mode, targetMs, kStreamEndMs);
    SkippingLanding result;
    for (const Frame &frame : frames) {
        if (frame.disposable && landing.neverDraws(frame.seconds)) continue;
        ++result.decoded;
        if (landing.offer(frame.seconds) == FrameLanding::Draw) {
            result.frame = frame.seconds;
            return result;
        }
    }
    result.frame = landing.endOfStream();
    return result;
}

std::vector<double> secondsOf(const std::vector<Frame> &frames) {
    std::vector<double> seconds;
    for (const Frame &frame : frames) seconds.push_back(frame.seconds);
    return seconds;
}

void exactSeekLandsOnTheFirstFrameAtTheTarget() {
    std::vector<double> fromKeyframe = framesFrom(6.0, 90, 30.0);

    assert(landingFrame(SeekMode::Exact, 8033, fromKeyframe, Stream::Continues) == fromKeyframe[61]);
}

void exactSeekBetweenTwoFramesLandsOnTheLaterFrame() {
    std::vector<double> fromKeyframe = framesFrom(6.0, 90, 30.0);

    assert(landingFrame(SeekMode::Exact, 8050, fromKeyframe, Stream::Continues) == fromKeyframe[62]);
}

void exactSeekLandsOnAFrameLessThanOneMillisecondBeforeTheTarget() {
    assert(landingFrame(SeekMode::Exact, 1000, {0.9667, 0.9991, 1.0324}, Stream::Continues) == 0.9991);
}

void exactSeekSkipsAFrameMoreThanOneMillisecondBeforeTheTarget() {
    assert(landingFrame(SeekMode::Exact, 1000, {0.9667, 0.9989, 1.0322}, Stream::Continues) == 1.0322);
}

void exactSeekToAPositionTheHardwareDecoderReportedLandsOnThatFrameInSoftware() {
    constexpr double kTicksPerSecond = 15360;
    constexpr int64_t kTicksPerFrame = 512;
    auto softwareSeconds = [&](int64_t frame) { return frame * kTicksPerFrame * (1.0 / kTicksPerSecond); };
    for (int64_t frame = 1; frame < 18'000; ++frame) {
        int64_t hardwareMicros = std::llround(frame * kTicksPerFrame * 1e6 / kTicksPerSecond);
        int64_t reportedMs = static_cast<int64_t>(hardwareMicros / 1000000.0 * 1000);
        std::vector<double> decoded = {softwareSeconds(frame - 1), softwareSeconds(frame), softwareSeconds(frame + 1)};

        assert(landingFrame(SeekMode::Exact, reportedMs, decoded, Stream::Continues) == decoded[1]);
    }
}

void exactSeekPastTheLastFrameLandsOnTheLastFrameAtEndOfStream() {
    std::vector<double> lastSecond = framesFrom(29.0, 30, 30.0);

    assert(landingFrame(SeekMode::Exact, 30'000, lastSecond, Stream::Ends) == lastSecond.back());
}

void exactSeekPastTheDecodedFramesDrawsNothingWhileTheStreamContinues() {
    std::vector<double> lastSecond = framesFrom(29.0, 30, 30.0);

    assert(!landingFrame(SeekMode::Exact, 30'000, lastSecond, Stream::Continues).has_value());
}

void endOfStreamWithoutADecodedFrameDrawsNothing() {
    assert(!landingFrame(SeekMode::Exact, 30'000, {}, Stream::Ends).has_value());
}

void endOfStreamAfterTheLandingDrawsNothingMore() {
    SeekLanding landing(SeekMode::Exact, 8033, kStreamEndMs);
    std::vector<double> fromKeyframe = framesFrom(6.0, 62, 30.0);
    for (size_t i = 0; i + 1 < fromKeyframe.size(); ++i) landing.offer(fromKeyframe[i]);
    assert(landing.offer(fromKeyframe.back()) == FrameLanding::Draw);

    assert(!landing.endOfStream().has_value());
}

void scrubSeekLandsOnTheFirstDecodedFrame() {
    std::vector<double> fromKeyframe = framesFrom(6.0, 90, 30.0);

    assert(landingFrame(SeekMode::Scrub, 8033, fromKeyframe, Stream::Continues) == 6.0);
}

void exactSeekSkippingDisposableFramesLandsOnTheSameFrameForEveryTarget() {
    std::vector<Frame> stream = wholeStreamWithTwoDisposableFramesInThree();
    for (int64_t targetMs = 0; targetMs <= kStreamEndMs + 1000; targetMs += 7) {
        assert(landSkippingDisposable(SeekMode::Exact, targetMs, stream).frame ==
               landingFrame(SeekMode::Exact, targetMs, secondsOf(stream), Stream::Ends));
    }
}

void exactSeekDecodesOnlyTheFramesLaterFramesNeedBeforeTheTarget() {
    std::vector<Frame> stream = wholeStreamWithTwoDisposableFramesInThree();

    SkippingLanding landed = landSkippingDisposable(SeekMode::Exact, 20'000, stream);

    assert(landed.frame == stream[600].seconds);
    assert(landed.decoded == 201);
}

void exactSeekPastTheEndDecodesEveryFrameOfTheFinalSecond() {
    std::vector<Frame> stream = wholeStreamWithTwoDisposableFramesInThree();
    assert(stream.back().disposable);

    SkippingLanding landed = landSkippingDisposable(SeekMode::Exact, kStreamEndMs + 1000, stream);

    assert(landed.frame == stream.back().seconds);
    assert(landed.decoded == 290 + 30);
}

void scrubSeekSkipsNothing() {
    SeekLanding landing(SeekMode::Scrub, 20'000, kStreamEndMs);

    for (double seconds : framesFrom(0.0, 900, 30.0)) assert(!landing.neverDraws(seconds));
}

}

int main() {
    exactSeekLandsOnTheFirstFrameAtTheTarget();
    exactSeekBetweenTwoFramesLandsOnTheLaterFrame();
    exactSeekLandsOnAFrameLessThanOneMillisecondBeforeTheTarget();
    exactSeekSkipsAFrameMoreThanOneMillisecondBeforeTheTarget();
    exactSeekToAPositionTheHardwareDecoderReportedLandsOnThatFrameInSoftware();
    exactSeekPastTheLastFrameLandsOnTheLastFrameAtEndOfStream();
    exactSeekPastTheDecodedFramesDrawsNothingWhileTheStreamContinues();
    endOfStreamWithoutADecodedFrameDrawsNothing();
    endOfStreamAfterTheLandingDrawsNothingMore();
    scrubSeekLandsOnTheFirstDecodedFrame();
    exactSeekSkippingDisposableFramesLandsOnTheSameFrameForEveryTarget();
    exactSeekDecodesOnlyTheFramesLaterFramesNeedBeforeTheTarget();
    exactSeekPastTheEndDecodesEveryFrameOfTheFinalSecond();
    scrubSeekSkipsNothing();

    std::printf("SeekLanding tests: all passed\n");
    return 0;
}
