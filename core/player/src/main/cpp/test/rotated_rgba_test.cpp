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

}

int main() {
    anUnturnedPictureIsCopiedAsIs();
    aQuarterTurnClockwiseStandsALyingPictureUp();
    aHalfTurnPutsThePictureUpsideDown();
    threeQuarterTurnsClockwiseTurnThePictureTheOtherWay();
    std::puts("RotatedRgba tests: all passed");
    return 0;
}
