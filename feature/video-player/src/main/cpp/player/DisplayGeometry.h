#pragma once

#include <cmath>
#include <cstdint>

namespace clip {

struct DisplayGeometry {
    int width;
    int height;
    int clockwiseDegrees;
};

inline int clockwiseQuarterTurnDegrees(double counterClockwiseDegrees) {
    if (!std::isfinite(counterClockwiseDegrees)) return 0;
    long quarterTurns = std::lround(-counterClockwiseDegrees / 90.0) % 4;
    return static_cast<int>((quarterTurns + 4) % 4) * 90;
}

inline DisplayGeometry displayGeometry(int codedWidth, int codedHeight, int sarNum, int sarDen,
                                       double counterClockwiseDegrees) {
    int width = codedWidth;
    if (sarNum > 0 && sarDen > 0 && sarNum != sarDen) {
        width = static_cast<int>((static_cast<int64_t>(codedWidth) * sarNum + sarDen / 2) / sarDen);
    }
    int clockwiseDegrees = clockwiseQuarterTurnDegrees(counterClockwiseDegrees);
    if (clockwiseDegrees % 180 != 0) return {codedHeight, width, clockwiseDegrees};
    return {width, codedHeight, clockwiseDegrees};
}

}
