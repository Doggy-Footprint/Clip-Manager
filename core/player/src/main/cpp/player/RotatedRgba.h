#pragma once

#include <algorithm>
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
    constexpr int kBlock = 64;
    const int64_t srcStride = srcStrideBytes;
    int64_t origin = 0;
    int64_t stepX = 4;
    int64_t stepY = srcStride;
    switch (clockwiseDegrees) {
        case 90: origin = (height - 1) * srcStride; stepX = -srcStride; stepY = 4; break;
        case 180: origin = (height - 1) * srcStride + (width - 1) * 4; stepX = -4; stepY = -srcStride; break;
        case 270: origin = static_cast<int64_t>(width - 1) * 4; stepX = srcStride; stepY = -4; break;
        default: break;
    }
    RgbaSize out = rotatedSize(width, height, clockwiseDegrees);
    for (int blockY = 0; blockY < out.height; blockY += kBlock) {
        int endY = std::min(blockY + kBlock, out.height);
        for (int blockX = 0; blockX < out.width; blockX += kBlock) {
            int endX = std::min(blockX + kBlock, out.width);
            for (int y = blockY; y < endY; ++y) {
                uint8_t *to = dst + y * static_cast<int64_t>(dstStrideBytes) + blockX * 4;
                const uint8_t *from = src + origin + y * stepY + blockX * stepX;
                for (int x = blockX; x < endX; ++x, to += 4, from += stepX) std::memcpy(to, from, 4);
            }
        }
    }
}

}
