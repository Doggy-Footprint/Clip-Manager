#pragma once

#include <chrono>

namespace clip {

class FirstOutputWatchdog {
public:
    using Time = std::chrono::steady_clock::time_point;
    static constexpr std::chrono::milliseconds kTimeout{1000};

    static Time now() { return std::chrono::steady_clock::now(); }

    void reset() {
        inputQueued_ = false;
        outputSeen_ = false;
        waited_ = {};
    }

    void beginFeed(Time at = now()) { feedStart_ = at; }

    void inputQueued(Time at = now()) {
        if (inputQueued_) return;
        inputQueued_ = true;
        feedStart_ = at;
    }

    void outputSeen() { outputSeen_ = true; }

    bool hasOutput() const { return outputSeen_; }

    void account(Time at = now()) {
        if (!inputQueued_ || outputSeen_) return;
        waited_ += at - feedStart_;
        feedStart_ = at;
    }

    bool stalled() const { return !outputSeen_ && inputQueued_ && waited_ >= kTimeout; }

private:
    bool inputQueued_ = false;
    bool outputSeen_ = false;
    std::chrono::steady_clock::duration waited_{};
    Time feedStart_{};
};

}
