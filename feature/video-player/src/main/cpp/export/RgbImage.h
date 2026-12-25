#pragma once

#include <cstddef>
#include <cstdint>
#include <vector>

namespace clip {

constexpr int kRgbBytes = 3;

struct RgbImage {
    int width = 0;
    int height = 0;
    std::vector<uint8_t> pixels;

    RgbImage() = default;
    RgbImage(int w, int h) : width(w), height(h), pixels(static_cast<size_t>(w) * h * kRgbBytes) {}

    int stride() const { return width * kRgbBytes; }
    const uint8_t *at(int x, int y) const { return &pixels[(static_cast<size_t>(y) * width + x) * kRgbBytes]; }
    uint8_t *at(int x, int y) { return &pixels[(static_cast<size_t>(y) * width + x) * kRgbBytes]; }
};

}
