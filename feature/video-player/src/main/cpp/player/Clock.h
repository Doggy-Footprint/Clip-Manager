#pragma once

#include <chrono>
#include <mutex>

namespace clip {

class Clock {
public:
    using Time = std::chrono::steady_clock::time_point;

    static Time now() { return std::chrono::steady_clock::now(); }

    void set(double mediaSeconds, Time at = now()) {
        std::lock_guard<std::mutex> lock(mutex_);
        base_ = mediaSeconds;
        anchor_ = at;
    }

    void setRate(double rate, Time at = now()) {
        std::lock_guard<std::mutex> lock(mutex_);
        rebase(at);
        rate_ = rate;
    }

    void pause(Time at = now()) {
        std::lock_guard<std::mutex> lock(mutex_);
        rebase(at);
        running_ = false;
    }

    void resume(Time at = now()) {
        std::lock_guard<std::mutex> lock(mutex_);
        rebase(at);
        running_ = true;
    }

    double get(Time at = now()) const {
        std::lock_guard<std::mutex> lock(mutex_);
        return mediaAt(at);
    }

    double wallSecondsUntil(double mediaSeconds, Time at = now()) const {
        std::lock_guard<std::mutex> lock(mutex_);
        return (mediaSeconds - mediaAt(at)) / rate_;
    }

    double rate() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return rate_;
    }

private:
    double mediaAt(Time at) const {
        if (!running_) return base_;
        return base_ + rate_ * std::chrono::duration<double>(at - anchor_).count();
    }

    void rebase(Time at) {
        base_ = mediaAt(at);
        anchor_ = at;
    }

    mutable std::mutex mutex_;
    double base_ = 0.0;
    Time anchor_{};
    double rate_ = 1.0;
    bool running_ = false;
};

}
