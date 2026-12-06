#include "RotatedRgba.h"

#include <cassert>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <vector>

using clip::copyRotatedRgba;
using clip::rotatedSize;

namespace {

constexpr int kWidth = 3;
constexpr int kHeight = 2;
constexpr int kPad = 2;

std::vector<uint32_t> source() {
    return {1, 2, 3,
            4, 5, 6};
}

std::vector<uint32_t> turn(int clockwiseDegrees) {
    std::vector<uint32_t> src = source();
    clip::RgbaSize size = rotatedSize(kWidth, kHeight, clockwiseDegrees);
    int dstStridePixels = size.width + kPad;
    std::vector<uint32_t> dst(static_cast<size_t>(dstStridePixels) * size.height, 0);
    copyRotatedRgba(reinterpret_cast<const uint8_t *>(src.data()), kWidth, kHeight, kWidth * 4,
                    reinterpret_cast<uint8_t *>(dst.data()), dstStridePixels * 4, clockwiseDegrees);
    std::vector<uint32_t> visible;
    for (int y = 0; y < size.height; ++y) {
        for (int x = 0; x < size.width; ++x) visible.push_back(dst[static_cast<size_t>(y) * dstStridePixels + x]);
    }
    for (int y = 0; y < size.height; ++y) {
        for (int x = size.width; x < dstStridePixels; ++x) assert(dst[static_cast<size_t>(y) * dstStridePixels + x] == 0);
    }
    return visible;
}

void anUnturnedPictureIsCopiedAsIs() {
    assert(turn(0) == source());
}

void aQuarterTurnClockwiseStandsALyingPictureUp() {
    clip::RgbaSize size = rotatedSize(kWidth, kHeight, 90);
    assert(size.width == kHeight && size.height == kWidth);
    assert(turn(90) == (std::vector<uint32_t>{4, 1,
                                              5, 2,
                                              6, 3}));
}

void aHalfTurnPutsThePictureUpsideDown() {
    clip::RgbaSize size = rotatedSize(kWidth, kHeight, 180);
    assert(size.width == kWidth && size.height == kHeight);
    assert(turn(180) == (std::vector<uint32_t>{6, 5, 4,
                                               3, 2, 1}));
}

void threeQuarterTurnsClockwiseTurnThePictureTheOtherWay() {
    clip::RgbaSize size = rotatedSize(kWidth, kHeight, 270);
    assert(size.width == kHeight && size.height == kWidth);
    assert(turn(270) == (std::vector<uint32_t>{3, 6,
                                               2, 5,
                                               1, 4}));
}

uint32_t pixelAt(int x, int y) {
    return static_cast<uint32_t>(y) << 16 | static_cast<uint32_t>(x);
}

void aFrameLargerThanOneBlockLandsEveryPixelWhereTheTurnPutsIt() {
    constexpr int width = 131;
    constexpr int height = 67;
    constexpr int srcStridePixels = width + 5;
    std::vector<uint32_t> src(static_cast<size_t>(srcStridePixels) * height, 0xFFFFFFFF);
    for (int y = 0; y < height; ++y) {
        for (int x = 0; x < width; ++x) src[static_cast<size_t>(y) * srcStridePixels + x] = pixelAt(x, y);
    }
    for (int degrees : {0, 90, 180, 270}) {
        clip::RgbaSize size = rotatedSize(width, height, degrees);
        int dstStridePixels = size.width + 3;
        std::vector<uint32_t> dst(static_cast<size_t>(dstStridePixels) * size.height, 0);
        copyRotatedRgba(reinterpret_cast<const uint8_t *>(src.data()), width, height, srcStridePixels * 4,
                        reinterpret_cast<uint8_t *>(dst.data()), dstStridePixels * 4, degrees);
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                int dx = x;
                int dy = y;
                if (degrees == 90) { dx = height - 1 - y; dy = x; }
                if (degrees == 180) { dx = width - 1 - x; dy = height - 1 - y; }
                if (degrees == 270) { dx = y; dy = width - 1 - x; }
                assert(dst[static_cast<size_t>(dy) * dstStridePixels + dx] == pixelAt(x, y));
            }
        }
        for (int y = 0; y < size.height; ++y) {
            for (int x = size.width; x < dstStridePixels; ++x) assert(dst[static_cast<size_t>(y) * dstStridePixels + x] == 0);
        }
    }
}

}

int main() {
    anUnturnedPictureIsCopiedAsIs();
    aQuarterTurnClockwiseStandsALyingPictureUp();
    aHalfTurnPutsThePictureUpsideDown();
    threeQuarterTurnsClockwiseTurnThePictureTheOtherWay();
    aFrameLargerThanOneBlockLandsEveryPixelWhereTheTurnPutsIt();
    std::puts("RotatedRgba tests: all passed");
    return 0;
}
