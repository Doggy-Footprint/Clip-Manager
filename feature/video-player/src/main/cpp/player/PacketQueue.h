#pragma once

#include <cstdint>
#include <deque>
#include <mutex>
#include <optional>

extern "C" {
#include <libavcodec/packet.h>
}

#include "Wakeup.h"

namespace clip {

struct TaggedPacket {
    AVPacket *packet;
    uint64_t generation;
};

class PacketQueue {
public:
    explicit PacketQueue(Wakeup &wakeup) : wakeup_(wakeup) {}
    PacketQueue(const PacketQueue &) = delete;
    PacketQueue &operator=(const PacketQueue &) = delete;
    ~PacketQueue() { clear(); }

    void push(AVPacket *packet, uint64_t generation) {
        {
            std::lock_guard<std::mutex> lock(mutex_);
            queue_.push_back({packet, generation});
        }
        wakeup_.notify();
    }

    void flush() {
        clear();
        wakeup_.notify();
    }

    std::optional<TaggedPacket> tryPop() {
        std::optional<TaggedPacket> front;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (queue_.empty()) return std::nullopt;
            front = queue_.front();
            queue_.pop_front();
        }
        wakeup_.notify();
        return front;
    }

    bool empty() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return queue_.empty();
    }

    size_t size() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return queue_.size();
    }

private:
    void clear() {
        std::lock_guard<std::mutex> lock(mutex_);
        for (auto &item : queue_) {
            av_packet_free(&item.packet);
        }
        queue_.clear();
    }

    Wakeup &wakeup_;
    mutable std::mutex mutex_;
    std::deque<TaggedPacket> queue_;
};

}
