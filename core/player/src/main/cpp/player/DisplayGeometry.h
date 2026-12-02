#pragma once

#include <cstdint>

namespace clip {

struct DisplayGeometry {
    int width;
    int height;
    int clockwiseDegrees;
};

inline DisplayGeometry displayGeometry(int codedWidth, int codedHeight, int sarNum, int sarDen,
                                       double counterClockwiseDegrees) {
    int width = codedWidth;
    if (sarNum > 0 && sarDen > 0 && sarNum != sarDen) {
        width = static_cast<int>((static_cast<int64_t>(codedWidth) * sarNum + sarDen / 2) / sarDen);
    }
    return {width, codedHeight, 0};
}

}
