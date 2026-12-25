#pragma once

#include <media/NdkMediaCodec.h>
#include <sys/types.h>

#include <atomic>
#include <cstdint>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavcodec/bsf.h>
}

#include "DecodeTimestamps.h"
#include "FirstOutputWatchdog.h"
#include "FramePresenter.h"
#include "Playback.h"
#include "VideoWindow.h"

namespace clip {

class HwVideoDecoder {
public:
    HwVideoDecoder(Playback &playback, FramePresenter &presenter, VideoWindow &window)
        : playback_(playback), presenter_(presenter), window_(window) {}
    HwVideoDecoder(const HwVideoDecoder &) = delete;
    HwVideoDecoder &operator=(const HwVideoDecoder &) = delete;

    bool open(const AVCodecParameters *params, AVRational timeBase, bool annexB, int rotationDegrees);
    bool active() const { return codec_ != nullptr; }
    bool disabled() const { return disabled_; }
    void disable() { disabled_ = true; }
    void flush();
    void decode(AVPacket *packet, uint64_t generation);
    void endStream(uint64_t generation);
    void close();

private:
    void openBitstreamFilter(const AVCodecParameters *params);
    void startCodec(const char *mime, const AVCodecParameters *params, int rotationDegrees);
    void feedAndDrain(AVPacket *packet, uint64_t generation);
    bool queueInput(AVPacket *packet);
    ssize_t dequeueInput(int64_t timeoutUs);
    ssize_t dequeueOutput(AMediaCodecBufferInfo *info, int64_t timeoutUs);
    void releaseOutput(ssize_t index, bool render);
    bool drainOutput(uint64_t generation, int64_t timeoutUs);
    bool drainReadyOutputs(uint64_t generation);
    void present(ssize_t index, double positionSeconds, uint64_t generation);
    void releaseHeldOutput();
    bool stalled();

    Playback &playback_;
    FramePresenter &presenter_;
    VideoWindow &window_;
    AMediaCodec *codec_ = nullptr;
    AVBSFContext *bsf_ = nullptr;
    AVRational timeBase_{1, 1};
    DecodeTimestamps timestamps_;
    FirstOutputWatchdog watchdog_;
    std::atomic<bool> disabled_{false};
    bool streamEnded_ = false;
    ssize_t heldOutput_ = -1;
};

}
