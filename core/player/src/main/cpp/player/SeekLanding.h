#pragma once

#include <cstdint>
#include <optional>

#include "SeekController.h"

namespace clip {

enum class FrameLanding { Hold, Draw };

class SeekLanding {
public:
    static constexpr int64_t kToleranceMs = 1;
    static constexpr int64_t kFinalStretchMs = 1000;

    SeekLanding(SeekMode mode, int64_t targetMs, int64_t streamEndMs)
        : mode_(mode), targetMs_(targetMs), streamEndMs_(streamEndMs) {}

    FrameLanding offer(double positionSeconds) {
        if (isBeforeTarget(positionSeconds)) {
            heldSeconds_ = positionSeconds;
            return FrameLanding::Hold;
        }
        heldSeconds_.reset();
        return FrameLanding::Draw;
    }

    bool neverDraws(double positionSeconds) const {
        return isBeforeTarget(positionSeconds) && positionSeconds * 1000.0 < streamEndMs_ - kFinalStretchMs;
    }

    std::optional<double> endOfStream() {
        std::optional<double> held = heldSeconds_;
        heldSeconds_.reset();
        return held;
    }

private:
    bool isBeforeTarget(double positionSeconds) const {
        return mode_ == SeekMode::Exact && positionSeconds * 1000.0 < targetMs_ - kToleranceMs;
    }

    SeekMode mode_;
    int64_t targetMs_;
    int64_t streamEndMs_;
    std::optional<double> heldSeconds_;
};

}
