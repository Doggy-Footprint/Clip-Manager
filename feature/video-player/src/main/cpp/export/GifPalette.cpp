#include "GifPalette.h"

#include <algorithm>
#include <limits>

namespace clip {

namespace {

constexpr int kBinBits = 5;
constexpr int kBinLevels = 1 << kBinBits;
constexpr int kBinWidth = 256 / kBinLevels;
constexpr size_t kBins = static_cast<size_t>(kBinLevels) * kBinLevels * kBinLevels;
constexpr uint32_t kOpaque = 0xFF000000;
constexpr int kDitherSpread = 16;
constexpr int kDitherSide = 8;
constexpr uint8_t kBayer[kDitherSide][kDitherSide] = {
        {0, 32, 8, 40, 2, 34, 10, 42},  {48, 16, 56, 24, 50, 18, 58, 26}, {12, 44, 4, 36, 14, 46, 6, 38},
        {60, 28, 52, 20, 62, 30, 54, 22}, {3, 35, 11, 43, 1, 33, 9, 41},  {51, 19, 59, 27, 49, 17, 57, 25},
        {15, 47, 7, 39, 13, 45, 5, 37}, {63, 31, 55, 23, 61, 29, 53, 21},
};

using Channel = uint64_t ColorBin::*;
constexpr Channel kChannels[] = {&ColorBin::red, &ColorBin::green, &ColorBin::blue};

size_t binOf(int red, int green, int blue) {
    return static_cast<size_t>(red / kBinWidth) << (2 * kBinBits) | static_cast<size_t>(green / kBinWidth) << kBinBits |
           static_cast<size_t>(blue / kBinWidth);
}

double meanOf(const ColorBin &bin, Channel channel) { return static_cast<double>(bin.*channel) / bin.count; }

ColorBin sumOf(const ColorBin *first, const ColorBin *last) {
    ColorBin sum;
    for (; first != last; ++first) {
        sum.count += first->count;
        for (Channel channel : kChannels) sum.*channel += first->*channel;
    }
    return sum;
}

struct ColorBox {
    ColorBin *first;
    ColorBin *last;
    ColorBin sum;
    Channel widest = kChannels[0];
    double spread = 0;

    ColorBox(ColorBin *from, ColorBin *to) : first(from), last(to), sum(sumOf(from, to)) {
        for (Channel channel : kChannels) {
            double mean = meanOf(sum, channel);
            double squares = 0;
            for (const ColorBin *bin = first; bin != last; ++bin) {
                double distance = meanOf(*bin, channel) - mean;
                squares += distance * distance * bin->count;
            }
            if (squares > spread) {
                spread = squares;
                widest = channel;
            }
        }
    }

    ColorBin *splitPoint() const {
        Channel channel = widest;
        double mean = meanOf(sum, channel);
        return std::partition(first, last, [&](const ColorBin &bin) { return meanOf(bin, channel) <= mean; });
    }

    uint32_t argb() const {
        auto level = [&](Channel channel) { return static_cast<uint32_t>(meanOf(sum, channel) + 0.5); };
        return kOpaque | level(&ColorBin::red) << 16 | level(&ColorBin::green) << 8 | level(&ColorBin::blue);
    }
};

std::vector<uint32_t> commonColors(std::vector<ColorBin> used, size_t limit) {
    if (used.empty()) return {kOpaque};
    std::vector<ColorBox> boxes{ColorBox(used.data(), used.data() + used.size())};
    while (boxes.size() < limit) {
        auto largest = std::max_element(boxes.begin(), boxes.end(),
                                        [](const ColorBox &a, const ColorBox &b) { return a.spread < b.spread; });
        if (largest->spread <= 0) break;
        ColorBin *middle = largest->splitPoint();
        if (middle == largest->last) break;
        ColorBox upper(middle, largest->last);
        *largest = ColorBox(largest->first, middle);
        boxes.push_back(upper);
    }
    std::vector<uint32_t> colors;
    for (const ColorBox &box : boxes) colors.push_back(box.argb());
    return colors;
}

int squaredDistance(uint32_t argb, int red, int green, int blue) {
    int dr = static_cast<int>(argb >> 16 & 0xFF) - red;
    int dg = static_cast<int>(argb >> 8 & 0xFF) - green;
    int db = static_cast<int>(argb & 0xFF) - blue;
    return dr * dr + dg * dg + db * db;
}

uint8_t nearestTo(const std::vector<uint32_t> &colors, int red, int green, int blue) {
    int best = std::numeric_limits<int>::max();
    size_t found = 0;
    for (size_t i = 0; i < colors.size(); ++i) {
        int distance = squaredDistance(colors[i], red, green, blue);
        if (distance < best) {
            best = distance;
            found = i;
        }
    }
    return static_cast<uint8_t>(found);
}

}

ColorHistogram::ColorHistogram() : bins_(kBins) {}

void ColorHistogram::add(const RgbImage &image) {
    for (size_t i = 0; i < image.pixels.size(); i += kRgbBytes) {
        const uint8_t *rgb = &image.pixels[i];
        ColorBin &bin = bins_[binOf(rgb[0], rgb[1], rgb[2])];
        ++bin.count;
        bin.red += rgb[0];
        bin.green += rgb[1];
        bin.blue += rgb[2];
    }
}

GifPalette::GifPalette(const ColorHistogram &histogram) : nearest_(kBins) {
    std::vector<ColorBin> used;
    std::copy_if(histogram.bins().begin(), histogram.bins().end(), std::back_inserter(used),
                 [](const ColorBin &bin) { return bin.count > 0; });
    std::vector<uint32_t> colors = commonColors(std::move(used), kTransparentEntry);
    argb_.fill(kOpaque);
    std::copy(colors.begin(), colors.end(), argb_.begin());
    argb_[kTransparentEntry] = 0;
    for (int red = kBinWidth / 2; red < 256; red += kBinWidth) {
        for (int green = kBinWidth / 2; green < 256; green += kBinWidth) {
            for (int blue = kBinWidth / 2; blue < 256; blue += kBinWidth) {
                nearest_[binOf(red, green, blue)] = nearestTo(colors, red, green, blue);
            }
        }
    }
}

void GifPalette::draw(const RgbImage &image, uint8_t *indexes, int stride) const {
    for (int y = 0; y < image.height; ++y) {
        for (int x = 0; x < image.width; ++x) {
            int shift = kBayer[y % kDitherSide][x % kDitherSide] * kDitherSpread / (kDitherSide * kDitherSide) - kDitherSpread / 2;
            auto level = [&](int channel) { return std::clamp(image.at(x, y)[channel] + shift, 0, 255); };
            indexes[y * stride + x] = nearest_[binOf(level(0), level(1), level(2))];
        }
    }
}

}
