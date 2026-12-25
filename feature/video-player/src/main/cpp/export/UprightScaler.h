#pragma once

#include <tuple>

#include "FfmpegPtr.h"
#include "RgbImage.h"

namespace clip {

class UprightScaler {
public:
    UprightScaler(double counterClockwiseDegrees, int maxSide)
        : counterClockwiseDegrees_(counterClockwiseDegrees), maxSide_(maxSide) {}

    RgbImage render(const AVFrame *frame, AVRational sampleAspectRatio);

private:
    using SourceShape = std::tuple<int, int, int, int, int>;

    void fixSize(const AVFrame *frame, AVRational sampleAspectRatio);
    void prepareFor(const AVFrame *frame);

    double counterClockwiseDegrees_;
    int maxSide_;
    int clockwiseDegrees_ = 0;
    int width_ = 0;
    int height_ = 0;
    SourceShape shape_{};
    ScalerPtr scaler_;
};

}
