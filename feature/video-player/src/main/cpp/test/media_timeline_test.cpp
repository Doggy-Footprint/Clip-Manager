#include "MediaTimeline.h"

#include <cassert>
#include <cmath>
#include <cstdio>

using clip::MediaTimeline;

namespace {

const MediaTimeline kOffsetOneHourTs(3'601'378'667);

bool near(double actual, double expected) { return std::fabs(actual - expected) < 1e-6; }

void test_PL5_normal_firstFrameOfATransportStreamIsAtTheStart() {
    assert(near(kOffsetOneHourTs.positionSeconds(3601.400000), 0.021333));
    assert(near(kOffsetOneHourTs.positionSeconds(3606.400000), 5.021333));
}

void test_PL5_normal_seekTargetIsCountedFromTheStart() {
    assert(kOffsetOneHourTs.streamMicros(0) == 3'601'378'667);
    assert(kOffsetOneHourTs.streamMicros(5'000) == 3'606'378'667);
}

void test_PL5_normal_subtitlesAreLookedUpOnTheStreamClock() {
    assert(kOffsetOneHourTs.streamMs(5'000) == 3'606'378);
}

void test_PL5_edge_negativeStartOfPrimedAudioShiftsPositionsForward() {
    MediaTimeline primed(-21'333);
    assert(near(primed.positionSeconds(0.0), 0.021333));
    assert(primed.streamMicros(1'000) == 978'667);
}

void test_PL5_boundary_fileThatStartsAtZeroKeepsStreamTime() {
    MediaTimeline zero;
    assert(near(zero.positionSeconds(12.5), 12.5));
    assert(zero.streamMicros(12'500) == 12'500'000);
    assert(zero.streamMs(12'500) == 12'500);
}

}

int main() {
    test_PL5_normal_firstFrameOfATransportStreamIsAtTheStart();
    test_PL5_normal_seekTargetIsCountedFromTheStart();
    test_PL5_normal_subtitlesAreLookedUpOnTheStreamClock();
    test_PL5_edge_negativeStartOfPrimedAudioShiftsPositionsForward();
    test_PL5_boundary_fileThatStartsAtZeroKeepsStreamTime();

    std::printf("MediaTimeline tests: all passed\n");
    return 0;
}
