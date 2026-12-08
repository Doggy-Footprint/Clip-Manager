#pragma once

#include <atomic>
#include <chrono>
#include <cstdint>
#include <mutex>
#include <optional>

namespace clip {

enum class SeekMode : int { Scrub = -1, Exact = 1 };

struct SeekRequest {
    int64_t positionMs;
    SeekMode mode;
    uint64_t generation;
};

class SeekController {
public:
    using Time = std::chrono::steady_clock::time_point;
    static constexpr std::chrono::milliseconds kLandingStallTimeout{2000};

    static Time now() { return std::chrono::steady_clock::now(); }

    uint64_t request(int64_t positionMs, SeekMode mode) {
        std::lock_guard<std::mutex> lock(mutex_);
        return requestLocked(positionMs, mode);
    }

    void markRendered(uint64_t generation) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (generation > rendered_) rendered_ = generation;
        landingWanted_ = false;
    }

    void markLandingProgress(uint64_t generation, Time at = now()) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (generation == latest_.generation) progressAt_ = at;
    }

    bool landingInProgress(uint64_t generation, Time at = now()) const {
        std::lock_guard<std::mutex> lock(mutex_);
        return rendered_ < generation && at - progressAt_ < kLandingStallTimeout;
    }

    uint64_t requestRestore(int64_t renderedMs) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (seekingLocked()) return requestLocked(latest_.positionMs, latest_.mode);
        return requestLocked(renderedMs, SeekMode::Exact);
    }

    SeekRequest latest() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return latest_;
    }

    int64_t positionMs(int64_t renderedMs) const {
        std::lock_guard<std::mutex> lock(mutex_);
        return seekingLocked() ? latest_.positionMs : renderedMs;
    }

    bool isSeeking() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return seekingLocked();
    }

    std::optional<SeekRequest> take(Time at = now()) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!pending_.has_value()) {
            return std::nullopt;
        }
        SeekRequest result = *pending_;
        pending_.reset();
        taken_ = Taken{result.generation, at};
        landingWanted_ = true;
        return result;
    }

    bool landingPending() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return landingWanted_;
    }

    std::optional<Time::duration> sinceTaken(uint64_t generation, Time at = now()) const {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!taken_.has_value() || taken_->generation != generation) return std::nullopt;
        return at - taken_->at;
    }

    bool hasPending() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return pending_.has_value();
    }

    uint64_t generation() const {
        return generation_.load(std::memory_order_relaxed);
    }

    bool isStale(uint64_t generation) const {
        return generation < generation_.load(std::memory_order_relaxed);
    }

private:
    struct Taken {
        uint64_t generation;
        Time at;
    };

    bool seekingLocked() const { return rendered_ < latest_.generation; }

    uint64_t requestLocked(int64_t positionMs, SeekMode mode) {
        uint64_t generation = generation_.fetch_add(1, std::memory_order_relaxed) + 1;
        latest_ = SeekRequest{positionMs, mode, generation};
        pending_ = latest_;
        progressAt_ = now();
        return generation;
    }

    std::atomic<uint64_t> generation_{0};
    mutable std::mutex mutex_;
    std::optional<SeekRequest> pending_;
    std::optional<Taken> taken_;
    SeekRequest latest_{0, SeekMode::Exact, 0};
    uint64_t rendered_ = 0;
    bool landingWanted_ = false;
    Time progressAt_{};
};

}
