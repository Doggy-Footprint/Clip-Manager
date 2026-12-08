#include "SeekStartGate.h"

#include <cassert>
#include <cstdio>
#include <optional>

using clip::SeekStartGate;

namespace {

constexpr AVRational kVideo{1, 90000};
constexpr AVRational kAudio{1, 48000};

int64_t videoTicks(double seconds) { return static_cast<int64_t>(seconds * 90000); }

int64_t audioTicks(double seconds) { return static_cast<int64_t>(seconds * 48000); }

int64_t micros(double seconds) { return static_cast<int64_t>(seconds * 1000000); }

void beforeAnySeekEveryPacketPasses() {
    SeekStartGate gate(kVideo);
    assert(gate.admitVideo(false, videoTicks(0.5), videoTicks(0.5)));
    assert(gate.admitAudio(audioTicks(0.1), kAudio));
}

void aSeekDropsPicturesUntilTheFirstKeyframe() {
    SeekStartGate gate(kVideo);
    gate.restart(std::nullopt);
    assert(!gate.admitVideo(false, videoTicks(9.9), videoTicks(9.9)));
    assert(gate.admitVideo(true, videoTicks(10.0), videoTicks(10.0)));
    assert(gate.admitVideo(false, videoTicks(10.1), videoTicks(10.1)));
}

void aScrubDropsSoundWhileItWaitsForThePicturesKeyframe() {
    SeekStartGate gate(kVideo);
    gate.restart(std::nullopt);
    assert(!gate.admitAudio(audioTicks(12.0), kAudio));
}

void aScrubStartsTheSoundAtThePicturesKeyframe() {
    SeekStartGate gate(kVideo);
    gate.restart(std::nullopt);
    assert(gate.admitVideo(true, videoTicks(10.0), videoTicks(10.0)));
    assert(!gate.admitAudio(audioTicks(9.98), kAudio));
    assert(gate.admitAudio(audioTicks(10.0), kAudio));
}

void onceTheSoundHasStartedLaterPacketsAreNotCompared() {
    SeekStartGate gate(kVideo);
    gate.restart(std::nullopt);
    gate.admitVideo(true, videoTicks(10.0), videoTicks(10.0));
    assert(gate.admitAudio(audioTicks(10.02), kAudio));
    assert(gate.admitAudio(audioTicks(9.5), kAudio));
}

void aKeyframeWithoutAPresentationTimeStartsTheSoundAtItsDecodeTime() {
    SeekStartGate gate(kVideo);
    gate.restart(std::nullopt);
    gate.admitVideo(true, AV_NOPTS_VALUE, videoTicks(10.0));
    assert(!gate.admitAudio(audioTicks(9.9), kAudio));
    assert(gate.admitAudio(audioTicks(10.0), kAudio));
}

void soundWithoutATimestampPassesOnceThePictureHasStarted() {
    SeekStartGate gate(kVideo);
    gate.restart(std::nullopt);
    gate.admitVideo(true, videoTicks(10.0), videoTicks(10.0));
    assert(gate.admitAudio(AV_NOPTS_VALUE, kAudio));
}

void anExactSeekStartsTheSoundAtItsTargetEvenBeforeThePictureKeyframe() {
    SeekStartGate gate(kVideo);
    gate.restart(micros(45.0));
    assert(!gate.admitAudio(audioTicks(44.99), kAudio));
    assert(gate.admitAudio(audioTicks(45.0), kAudio));
    assert(!gate.admitVideo(false, videoTicks(44.0), videoTicks(44.0)));
}

void anExactSeekKeepsComparingWithItsTarget() {
    SeekStartGate gate(kVideo);
    gate.restart(micros(45.0));
    gate.admitVideo(true, videoTicks(40.0), videoTicks(40.0));
    assert(gate.admitAudio(audioTicks(45.1), kAudio));
    assert(!gate.admitAudio(audioTicks(44.5), kAudio));
}

void aNewSeekWaitsForAKeyframeAgain() {
    SeekStartGate gate(kVideo);
    gate.restart(micros(45.0));
    gate.admitVideo(true, videoTicks(40.0), videoTicks(40.0));
    gate.restart(std::nullopt);
    assert(!gate.admitVideo(false, videoTicks(20.5), videoTicks(20.5)));
    assert(!gate.admitAudio(audioTicks(46.0), kAudio));
    assert(gate.admitVideo(true, videoTicks(20.0), videoTicks(20.0)));
    assert(gate.admitAudio(audioTicks(20.0), kAudio));
}

}

int main() {
    beforeAnySeekEveryPacketPasses();
    aSeekDropsPicturesUntilTheFirstKeyframe();
    aScrubDropsSoundWhileItWaitsForThePicturesKeyframe();
    aScrubStartsTheSoundAtThePicturesKeyframe();
    onceTheSoundHasStartedLaterPacketsAreNotCompared();
    aKeyframeWithoutAPresentationTimeStartsTheSoundAtItsDecodeTime();
    soundWithoutATimestampPassesOnceThePictureHasStarted();
    anExactSeekStartsTheSoundAtItsTargetEvenBeforeThePictureKeyframe();
    anExactSeekKeepsComparingWithItsTarget();
    aNewSeekWaitsForAKeyframeAgain();
    std::puts("SeekStartGate tests: all passed");
    return 0;
}
