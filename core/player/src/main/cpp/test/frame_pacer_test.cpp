#include "FramePacer.h"

#include <atomic>
#include <cassert>
#include <chrono>
#include <cstdio>
#include <thread>

using clip::Clock;
using clip::FramePacer;
using clip::SeekController;
using clip::SeekMode;
using std::chrono::milliseconds;

namespace {

struct Playback {
    Playback(double mediaSeconds) {
        clock.set(mediaSeconds);
        clock.resume();
        generation = seeks.request(static_cast<int64_t>(mediaSeconds * 1000), SeekMode::Keyframe);
    }

    Clock clock;
    SeekController seeks;
    std::atomic<bool> running{true};
    std::atomic<bool> playing{true};
    uint64_t generation = 0;
    FramePacer pacer{clock, seeks, running, playing};
};

struct Timed {
    bool shown;
    double seconds;
};

Timed waitFor(Playback &playback, double pts) {
    auto start = std::chrono::steady_clock::now();
    bool shown = playback.pacer.waitFor(pts, playback.generation);
    return {shown, std::chrono::duration<double>(std::chrono::steady_clock::now() - start).count()};
}

void test_PL3_normal_backwardSeekEndsTheWaitForAFrameOfTheOldPosition() {
    Playback playback(100.0);
    std::thread seekBack([&] {
        std::this_thread::sleep_for(milliseconds(30));
        playback.seeks.request(90'000, SeekMode::Keyframe);
        playback.clock.set(90.0);
        std::this_thread::sleep_for(milliseconds(1500));
        playback.running = false;
    });

    Timed result = waitFor(playback, 100.5);
    seekBack.join();

    assert(!result.shown);
    assert(result.seconds < 0.3);
}

void test_PL3_normal_frameIsShownWhenItsTimeComes() {
    Playback playback(10.0);

    Timed result = waitFor(playback, 10.05);

    assert(result.shown);
    assert(result.seconds > 0.04);
    assert(result.seconds < 0.3);
}

void test_PL3_edge_pauseEndsTheWaitAndKeepsTheFrameOnScreen() {
    Playback playback(10.0);
    std::thread pause([&] {
        std::this_thread::sleep_for(milliseconds(30));
        playback.playing = false;
        playback.clock.pause();
    });

    Timed result = waitFor(playback, 12.0);
    pause.join();

    assert(result.shown);
    assert(result.seconds < 0.3);
}

void test_PL3_boundary_lateFrameIsShownAtOnce() {
    Playback playback(10.0);

    Timed result = waitFor(playback, 9.0);

    assert(result.shown);
    assert(result.seconds < 0.05);
}

}

int main() {
    test_PL3_normal_backwardSeekEndsTheWaitForAFrameOfTheOldPosition();
    test_PL3_normal_frameIsShownWhenItsTimeComes();
    test_PL3_edge_pauseEndsTheWaitAndKeepsTheFrameOnScreen();
    test_PL3_boundary_lateFrameIsShownAtOnce();

    std::printf("FramePacer tests: all passed\n");
    return 0;
}
