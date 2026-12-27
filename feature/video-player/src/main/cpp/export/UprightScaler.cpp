#include "UprightScaler.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <utility>

#include "../player/DisplayGeometry.h"

namespace clip {

namespace {

constexpr int kTallestStandardDefinition = 576;
constexpr int kUnchanged = 1 << 16;

bool usesFullRange(const AVFrame *frame) {
    switch (frame->format) {
        case AV_PIX_FMT_YUVJ420P:
        case AV_PIX_FMT_YUVJ422P:
        case AV_PIX_FMT_YUVJ444P:
            return true;
        default:
            return frame->color_range == AVCOL_RANGE_JPEG;
    }
}

int colorMatrixOf(const AVFrame *frame) {
    if (frame->colorspace != AVCOL_SPC_UNSPECIFIED && frame->colorspace != AVCOL_SPC_RGB) return frame->colorspace;
    return frame->height > kTallestStandardDefinition ? SWS_CS_ITU709 : SWS_CS_ITU601;
}

RgbImage turned(const RgbImage &image, int clockwiseDegrees) {
    if (clockwiseDegrees == 0) return image;
    bool sideways = clockwiseDegrees != 180;
    RgbImage result(sideways ? image.height : image.width, sideways ? image.width : image.height);
    for (int y = 0; y < image.height; ++y) {
        for (int x = 0; x < image.width; ++x) {
            int toX = clockwiseDegrees == 90 ? image.height - 1 - y : clockwiseDegrees == 180 ? image.width - 1 - x : y;
            int toY = clockwiseDegrees == 90 ? x : clockwiseDegrees == 180 ? image.height - 1 - y : image.width - 1 - x;
            std::memcpy(result.at(toX, toY), image.at(x, y), kRgbBytes);
        }
    }
    return result;
}

}

RgbImage UprightScaler::render(const AVFrame *frame, AVRational sampleAspectRatio) {
    if (width_ == 0) fixSize(frame, sampleAspectRatio);
    prepareFor(frame);
    RgbImage scaled(width_, height_);
    if (!scaler_) return turned(scaled, clockwiseDegrees_);
    uint8_t *planes[4] = {scaled.pixels.data(), nullptr, nullptr, nullptr};
    int strides[4] = {scaled.stride(), 0, 0, 0};
    sws_scale(scaler_.get(), frame->data, frame->linesize, 0, frame->height, planes, strides);
    return turned(scaled, clockwiseDegrees_);
}

void UprightScaler::fixSize(const AVFrame *frame, AVRational sampleAspectRatio) {
    DisplayGeometry shown = displayGeometry(frame->width, frame->height, sampleAspectRatio.num, sampleAspectRatio.den,
                                            counterClockwiseDegrees_);
    double scale = std::min(1.0, static_cast<double>(maxSide_) / std::max(shown.width, shown.height));
    clockwiseDegrees_ = shown.clockwiseDegrees;
    width_ = std::max(1, static_cast<int>(std::lround(shown.width * scale)));
    height_ = std::max(1, static_cast<int>(std::lround(shown.height * scale)));
    if (clockwiseDegrees_ % 180 != 0) std::swap(width_, height_);
}

void UprightScaler::prepareFor(const AVFrame *frame) {
    SourceShape shape{frame->width, frame->height, frame->format, colorMatrixOf(frame), usesFullRange(frame)};
    if (scaler_ && shape == shape_) return;
    shape_ = shape;
    scaler_.reset(sws_getContext(frame->width, frame->height, static_cast<AVPixelFormat>(frame->format), width_, height_,
                                 AV_PIX_FMT_RGB24, SWS_BICUBIC | SWS_ACCURATE_RND, nullptr, nullptr, nullptr));
    if (!scaler_) return;
    sws_setColorspaceDetails(scaler_.get(), sws_getCoefficients(colorMatrixOf(frame)), usesFullRange(frame),
                             sws_getCoefficients(SWS_CS_DEFAULT), 1, 0, kUnchanged, kUnchanged);
}

}
