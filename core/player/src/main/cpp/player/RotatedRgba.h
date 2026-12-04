#pragma once

#include <cstdint>
#include <cstring>

namespace clip {

struct RgbaSize {
    int width;
    int height;
};

inline RgbaSize rotatedSize(int width, int height, int clockwiseDegrees) {
    if (clockwiseDegrees % 180 != 0) return {height, width};
    return {width, height};
}

inline void copyRotatedRgba(const uint8_t *src, int width, int height, int srcStrideBytes, uint8_t *dst,
                            int dstStrideBytes, int clockwiseDegrees) {
    for (int y = 0; y < height; ++y) {
        const uint8_t *row = src + static_cast<int64_t>(y) * srcStrideBytes;
        for (int x = 0; x < width; ++x) {
            int dx = x;
            int dy = y;
            switch (clockwiseDegrees) {
                case 90: dx = height - 1 - y; dy = x; break;
                case 180: dx = width - 1 - x; dy = height - 1 - y; break;
                case 270: dx = y; dy = width - 1 - x; break;
                default: break;
            }
            std::memcpy(dst + static_cast<int64_t>(dy) * dstStrideBytes + static_cast<int64_t>(dx) * 4, row + x * 4, 4);
        }
    }
}

}
