#pragma once

#include <cstdint>
#include <optional>

#include "SeekController.h"

namespace clip {

enum class FrameLanding { Hold, Draw };

class SeekLanding {
public:
    SeekLanding() = default;
    SeekLanding(SeekMode, int64_t) {}

    FrameLanding offer(double) { return FrameLanding::Draw; }

    std::optional<double> endOfStream() { return std::nullopt; }
};

}
