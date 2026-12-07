#pragma once

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdint>
#include <thread>

#include "Clock.h"
#include "SeekController.h"

namespace clip {

class FramePacer {
public:
    static constexpr double kDueSeconds = 0.005;
    static constexpr double kMaxSleepSeconds = 0.02;

    FramePacer(const Clock &clock, const SeekController &seeks, const std::atomic<bool> &running,
               const std::atomic<bool> &playing)
        : clock_(clock), seeks_(seeks), running_(running), playing_(playing) {}

    bool waitFor(double ptsSeconds, uint64_t generation) const {
        while (running_ && playing_ && !seeks_.isStale(generation)) {
            double wait = clock_.wallSecondsUntil(ptsSeconds);
            if (wait <= kDueSeconds) break;
            std::this_thread::sleep_for(std::chrono::duration<double>(std::min(wait, kMaxSleepSeconds)));
        }
        return !seeks_.isStale(generation);
    }

private:
    const Clock &clock_;
    const SeekController &seeks_;
    const std::atomic<bool> &running_;
    const std::atomic<bool> &playing_;
};

}
