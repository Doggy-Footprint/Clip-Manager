#pragma once

#include <cstdint>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libswscale/swscale.h>
}

#include "FramePresenter.h"
#include "Playback.h"
#include "VideoWindow.h"

namespace clip {

class SwVideoDecoder {
public:
    SwVideoDecoder(Playback &playback, FramePresenter &presenter, VideoWindow &window);
    SwVideoDecoder(const SwVideoDecoder &) = delete;
    SwVideoDecoder &operator=(const SwVideoDecoder &) = delete;
    ~SwVideoDecoder();

    bool open(const AVCodecParameters *params, AVRational timeBase, int rotationDegrees);
    void flush();
    void dropHeld();
    void decode(AVPacket *packet, uint64_t generation);
    void close();

private:
    double positionOf(const AVFrame *frame) const;
    void present(double positionSeconds, uint64_t generation);
    void endStream(uint64_t generation);
    void render(const AVFrame *frame);

    Playback &playback_;
    FramePresenter &presenter_;
    VideoWindow &window_;
    AVCodecContext *context_ = nullptr;
    SwsContext *sws_ = nullptr;
    AVFrame *frame_ = nullptr;
    AVFrame *held_ = nullptr;
    AVRational timeBase_{1, 1};
    int rotationDegrees_ = 0;
};

}
