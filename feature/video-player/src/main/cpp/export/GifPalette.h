#pragma once

#include <array>
#include <cstdint>
#include <vector>

#include "RgbImage.h"

namespace clip {

constexpr int kPaletteEntries = 256;
constexpr int kTransparentEntry = kPaletteEntries - 1;

struct ColorBin {
    uint64_t count = 0;
    uint64_t red = 0;
    uint64_t green = 0;
    uint64_t blue = 0;
};

class ColorHistogram {
public:
    ColorHistogram();

    void add(const RgbImage &image);
    const std::vector<ColorBin> &bins() const { return bins_; }

private:
    std::vector<ColorBin> bins_;
};

class GifPalette {
public:
    explicit GifPalette(const ColorHistogram &histogram);

    const std::array<uint32_t, kPaletteEntries> &argb() const { return argb_; }
    void draw(const RgbImage &image, uint8_t *indexes, int stride) const;

private:
    std::array<uint32_t, kPaletteEntries> argb_{};
    std::vector<uint8_t> nearest_;
};

}
