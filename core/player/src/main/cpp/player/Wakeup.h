#pragma once

#include <chrono>
#include <condition_variable>
#include <mutex>

namespace clip {

class Wakeup {
public:
    void notify() {
        { std::lock_guard<std::mutex> lock(mutex_); }
        cond_.notify_all();
    }

    template <typename Ready>
    void wait(Ready ready) {
        std::unique_lock<std::mutex> lock(mutex_);
        cond_.wait(lock, ready);
    }

    template <typename Ready>
    bool waitFor(std::chrono::steady_clock::duration timeout, Ready ready) {
        std::unique_lock<std::mutex> lock(mutex_);
        return cond_.wait_for(lock, timeout, ready);
    }

private:
    std::mutex mutex_;
    std::condition_variable cond_;
};

}
