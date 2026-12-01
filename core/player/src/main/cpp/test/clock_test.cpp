#include "Clock.h"

#include <cassert>
#include <chrono>
#include <cmath>
#include <cstdio>

using clip::Clock;
using std::chrono::milliseconds;

namespace {

const Clock::Time kStart = Clock::Time{} + std::chrono::hours(1);

bool near(double actual, double expected) { return std::fabs(actual - expected) < 1e-9; }

struct RunningClock {
    RunningClock(double mediaSeconds, double rate) {
        clock.set(mediaSeconds, kStart);
        clock.setRate(rate, kStart);
        clock.resume(kStart);
    }
    Clock clock;
};

double mediaAt(double mediaSeconds, double rate, Clock::Time at) {
    return RunningClock(mediaSeconds, rate).clock.get(at);
}

double wallUntil(double mediaSeconds, double rate, double target) {
    return RunningClock(mediaSeconds, rate).clock.wallSecondsUntil(target, kStart);
}

void test_P8_normal_mediaTimeAdvancesSpeedTimesWallTime() {
    assert(near(mediaAt(10.0, 2.0, kStart + milliseconds(1500)), 13.0));
    assert(near(mediaAt(10.0, 0.5, kStart + milliseconds(1500)), 10.75));
    assert(near(mediaAt(10.0, 1.0, kStart + milliseconds(1500)), 11.5));
}

void test_P8_normal_speedChangeKeepsMediaTimeContinuous() {
    RunningClock running(0.0, 2.0);
    Clock &clock = running.clock;

    clock.setRate(0.5, kStart + milliseconds(1000));

    assert(near(clock.get(kStart + milliseconds(1000)), 2.0));
    assert(near(clock.get(kStart + milliseconds(3000)), 3.0));
}

void test_P8_normal_wallTimeUntilAFrameIsMediaGapOverSpeed() {
    assert(near(wallUntil(5.0, 2.0, 5.5), 0.25));
    assert(near(wallUntil(5.0, 0.5, 5.5), 1.0));
    assert(near(wallUntil(5.0, 2.0, 4.0), -0.5));
}

void test_P8_normal_twelveSecondsOfMediaTakeSixWallSecondsAtDoubleSpeed() {
    RunningClock running(0.0, 2.0);
    Clock &clock = running.clock;

    assert(near(clock.wallSecondsUntil(12.0, kStart), 6.0));
    assert(near(clock.get(kStart + milliseconds(6000)), 12.0));
}

void test_P8_edge_pausedClockHoldsMediaTimeAtAnySpeed() {
    RunningClock running(4.0, 2.0);
    Clock &clock = running.clock;

    clock.pause(kStart + milliseconds(500));
    assert(near(clock.get(kStart + milliseconds(5000)), 5.0));

    clock.resume(kStart + milliseconds(5000));
    assert(near(clock.get(kStart + milliseconds(5500)), 6.0));
}

void test_P8_edge_setWhilePausedStaysPaused() {
    RunningClock running(0.0, 1.0);
    Clock &clock = running.clock;
    clock.pause(kStart);

    clock.set(30.0, kStart + milliseconds(100));

    assert(near(clock.get(kStart + milliseconds(900)), 30.0));
}

void test_P8_boundary_freshClockIsPausedAtZeroAndRunsAtNormalSpeed() {
    Clock clock;
    assert(near(clock.get(kStart), 0.0));
    assert(near(clock.rate(), 1.0));

    clock.resume(kStart);
    assert(near(clock.get(kStart + milliseconds(250)), 0.25));
}

}

int main() {
    test_P8_normal_mediaTimeAdvancesSpeedTimesWallTime();
    test_P8_normal_speedChangeKeepsMediaTimeContinuous();
    test_P8_normal_wallTimeUntilAFrameIsMediaGapOverSpeed();
    test_P8_normal_twelveSecondsOfMediaTakeSixWallSecondsAtDoubleSpeed();
    test_P8_edge_pausedClockHoldsMediaTimeAtAnySpeed();
    test_P8_edge_setWhilePausedStaysPaused();
    test_P8_boundary_freshClockIsPausedAtZeroAndRunsAtNormalSpeed();

    std::printf("Clock tests: all passed\n");
    return 0;
}
