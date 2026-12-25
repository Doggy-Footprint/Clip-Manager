#pragma once

#include <cstdint>
#include <optional>

extern "C" {
#include <libavcodec/avcodec.h>
}

#include "DecoderGate.h"
#include "DisposablePictures.h"
#include "FramePresenter.h"
#include "HwVideoDecoder.h"
#include "PacketQueue.h"
#include "Playback.h"
#include "SwVideoDecoder.h"
#include "VideoWindow.h"

namespace clip {

struct VideoSource {
    const AVCodecParameters *params;
    AVRational timeBase;
    bool annexB;
    int rotationDegrees;
    int viewRotationDegrees;
    int64_t durationMs;
    int64_t endMs;
};

class VideoRenderer {
public:
    VideoRenderer(Playback &playback, VideoWindow &window, const VideoSource &source);
    VideoRenderer(const VideoRenderer &) = delete;
    VideoRenderer &operator=(const VideoRenderer &) = delete;

    void run();
    void inheritDecoderChoice(const VideoRenderer &previous);
    void closeDecoder();

private:
    void reopenDecoder();
    bool openDecoder();
    bool wantsFrames() const;
    void process(TaggedPacket tagged);
    std::optional<PacketAdmission> admit(const TaggedPacket &tagged);
    void prepare(uint64_t generation, PacketAdmission admission);
    void flushDecoders();
    bool skipsDisposable(const AVPacket *packet) const;
    void feed(AVPacket *packet, uint64_t generation);

    Playback &playback_;
    VideoWindow &window_;
    VideoSource source_;
    DisposablePictures disposablePictures_;
    FramePresenter presenter_;
    HwVideoDecoder hw_;
    SwVideoDecoder sw_;
    DecoderGate gate_;
    bool decoderReady_ = false;
};

}
