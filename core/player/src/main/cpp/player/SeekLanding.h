#pragma once

#include <cstdint>
#include <optional>

#include "SeekController.h"

namespace clip {

enum class FrameLanding { Hold, Draw };

class SeekLanding {
public:
    static constexpr int64_t kToleranceMs = 1;

    SeekLanding() = default;
    SeekLanding(SeekMode mode, int64_t targetMs) : mode_(mode), targetMs_(targetMs) {}

    FrameLanding offer(double positionSeconds) {
        if (mode_ == SeekMode::Exact && positionSeconds * 1000.0 < targetMs_ - kToleranceMs) {
            heldSeconds_ = positionSeconds;
            return FrameLanding::Hold;
        }
        heldSeconds_.reset();
        return FrameLanding::Draw;
    }

    std::optional<double> endOfStream() {
        std::optional<double> held = heldSeconds_;
        heldSeconds_.reset();
        return held;
    }

private:
    SeekMode mode_ = SeekMode::Keyframe;
    int64_t targetMs_ = 0;
    std::optional<double> heldSeconds_;
};

}
