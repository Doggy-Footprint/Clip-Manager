#pragma once

#include <atomic>
#include <chrono>
#include <cstdint>
#include <optional>

#include "Clock.h"
#include "MediaTimeline.h"
#include "PacketQueue.h"
#include "PlaybackEnd.h"
#include "SeekController.h"
#include "Wakeup.h"

namespace clip {

struct Playback {
    Wakeup wake;
    PacketQueue videoQueue{wake};
    PacketQueue audioQueue{wake};
    SeekController seeks;
    Clock clock;
    MediaTimeline timeline;
    std::optional<PlaybackEnd> end;
    std::atomic<bool> running{false};
    std::atomic<bool> playing{false};
    std::atomic<bool> pendingImmediateFrame{false};
    std::atomic<bool> surfaceChanged{false};
    std::atomic<int64_t> positionMs{0};
    std::chrono::steady_clock::time_point seekStart{};
};

}
