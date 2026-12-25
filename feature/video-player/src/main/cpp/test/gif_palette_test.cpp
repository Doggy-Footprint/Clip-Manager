#include "../export/GifPalette.h"

#include <cassert>
#include <cmath>
#include <cstdio>
#include <set>
#include <vector>

using clip::ColorHistogram;
using clip::GifPalette;
using clip::RgbImage;

namespace {

RgbImage filled(int width, int height, uint8_t red, uint8_t green, uint8_t blue) {
    RgbImage image(width, height);
    for (int y = 0; y < height; ++y) {
        for (int x = 0; x < width; ++x) {
            uint8_t *rgb = image.at(x, y);
            rgb[0] = red;
            rgb[1] = green;
            rgb[2] = blue;
        }
    }
    return image;
}

GifPalette paletteOf(const RgbImage &image) {
    ColorHistogram histogram;
    histogram.add(image);
    return GifPalette(histogram);
}

std::vector<uint32_t> drawn(const GifPalette &palette, const RgbImage &image) {
    std::vector<uint8_t> indexes(static_cast<size_t>(image.width) * image.height);
    palette.draw(image, indexes.data(), image.width);
    std::vector<uint32_t> colors;
    for (uint8_t index : indexes) colors.push_back(palette.argb()[index]);
    return colors;
}

void aFlatImageKeepsItsExactColor() {
    RgbImage image = filled(16, 16, 200, 17, 90);
    for (uint32_t color : drawn(paletteOf(image), image)) assert(color == 0xFFC8115A);
}

void aSmoothGradientKeepsItsBrightnessInEveryBlock() {
    RgbImage image(256, 64);
    for (int y = 0; y < image.height; ++y) {
        for (int x = 0; x < image.width; ++x) {
            uint8_t *rgb = image.at(x, y);
            rgb[0] = static_cast<uint8_t>(x);
            rgb[1] = static_cast<uint8_t>(y * 4);
            rgb[2] = static_cast<uint8_t>(255 - x);
        }
    }
    std::vector<uint32_t> colors = drawn(paletteOf(image), image);
    for (int top = 0; top < image.height; top += 8) {
        for (int left = 0; left < image.width; left += 8) {
            double wanted = 0;
            double got = 0;
            for (int y = top; y < top + 8; ++y) {
                for (int x = left; x < left + 8; ++x) {
                    uint32_t color = colors[static_cast<size_t>(y) * image.width + x];
                    wanted += image.at(x, y)[0] + image.at(x, y)[1] + image.at(x, y)[2];
                    got += (color >> 16 & 0xFF) + (color >> 8 & 0xFF) + (color & 0xFF);
                }
            }
            assert(std::fabs(wanted - got) / 64 < 24);
        }
    }
    assert(std::set<uint32_t>(colors.begin(), colors.end()).size() > 128);
}

void picturesNeverUseTheTransparentEntry() {
    GifPalette palette = paletteOf(filled(4, 4, 0, 0, 0));
    assert(palette.argb()[clip::kTransparentEntry] >> 24 == 0);
    for (int i = 0; i < clip::kTransparentEntry; ++i) assert(palette.argb()[i] >> 24 == 0xFF);
    for (uint32_t color : drawn(palette, filled(8, 8, 255, 255, 255))) assert(color >> 24 == 0xFF);
}

}

int main() {
    aFlatImageKeepsItsExactColor();
    aSmoothGradientKeepsItsBrightnessInEveryBlock();
    picturesNeverUseTheTransparentEntry();
    std::puts("GifPalette tests: all passed");
    return 0;
}
