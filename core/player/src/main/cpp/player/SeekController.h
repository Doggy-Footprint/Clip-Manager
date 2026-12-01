#pragma once

#include <atomic>
#include <cstdint>
#include <mutex>
#include <optional>

namespace clip {

struct SeekRequest {
    int64_t positionMs;
    int mode;
    uint64_t generation;
};

class SeekController {
public:
    uint64_t request(int64_t positionMs, int mode) {
        std::lock_guard<std::mutex> lock(mutex_);
        uint64_t generation = generation_.fetch_add(1, std::memory_order_relaxed) + 1;
        pending_ = SeekRequest{positionMs, mode, generation};
        return generation;
    }

    std::optional<SeekRequest> take() {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!pending_.has_value()) {
            return std::nullopt;
        }
        SeekRequest result = *pending_;
        pending_.reset();
        return result;
    }

    uint64_t generation() const {
        return generation_.load(std::memory_order_relaxed);
    }

    bool isStale(uint64_t generation) const {
        return generation < generation_.load(std::memory_order_relaxed);
    }

private:
    std::atomic<uint64_t> generation_{0};
    std::mutex mutex_;
    std::optional<SeekRequest> pending_;
};

}
