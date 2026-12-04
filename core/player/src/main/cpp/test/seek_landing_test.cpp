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

std::vector<double> framesFrom(double firstSeconds, int count, double fps) {
    std::vector<double> frames;
    for (int i = 0; i < count; ++i) frames.push_back(firstSeconds + i / fps);
    return frames;
}

std::optional<double> landingFrame(SeekMode mode, int64_t targetMs, const std::vector<double> &decoded, Stream stream) {
    SeekLanding landing(mode, targetMs);
    for (double frame : decoded) {
        if (landing.offer(frame) == FrameLanding::Draw) return frame;
    }
    return stream == Stream::Ends ? landing.endOfStream() : std::nullopt;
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
    SeekLanding landing(SeekMode::Exact, 8033);
    std::vector<double> fromKeyframe = framesFrom(6.0, 62, 30.0);
    for (size_t i = 0; i + 1 < fromKeyframe.size(); ++i) landing.offer(fromKeyframe[i]);
    assert(landing.offer(fromKeyframe.back()) == FrameLanding::Draw);

    assert(!landing.endOfStream().has_value());
}

void keyframeSeekLandsOnTheFirstDecodedFrame() {
    std::vector<double> fromKeyframe = framesFrom(6.0, 90, 30.0);

    assert(landingFrame(SeekMode::Keyframe, 8033, fromKeyframe, Stream::Continues) == 6.0);
}

void scrubSeekLandsOnTheFirstDecodedFrame() {
    std::vector<double> fromKeyframe = framesFrom(6.0, 90, 30.0);

    assert(landingFrame(SeekMode::Scrub, 8033, fromKeyframe, Stream::Continues) == 6.0);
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
    keyframeSeekLandsOnTheFirstDecodedFrame();
    scrubSeekLandsOnTheFirstDecodedFrame();

    std::printf("SeekLanding tests: all passed\n");
    return 0;
}
