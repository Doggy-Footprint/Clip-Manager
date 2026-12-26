#pragma once

#include <cstdint>
#include <string>

#include "../player/MediaTimeline.h"
#include "Export.h"
#include "FfmpegPtr.h"

namespace clip {

class VideoFrames {
public:
    explicit VideoFrames(const std::string &path);

    ExportStatus status() const { return status_; }
    int64_t durationMs() const { return durationMs_; }
    double counterClockwiseDegrees() const { return counterClockwiseDegrees_; }

    void startAt(int64_t positionMs);
    void decodeOnlyKeyframes(bool only) { codec_->skip_frame = only ? AVDISCARD_NONKEY : AVDISCARD_DEFAULT; }
    bool next();

    AVFrame *frame() const { return frame_.get(); }
    int64_t frameMs() const { return frameMs_; }
    AVRational sampleAspectRatio() const;

private:
    void seekTo(int64_t positionMs);
    bool decodeNext();
    void feedDecoder();
    int64_t positionOf(const AVFrame *frame) const;

    ExportStatus status_ = ExportStatus::Unreadable;
    InputPtr input_;
    CodecPtr codec_;
    FramePtr frame_{av_frame_alloc()};
    PacketPtr packet_{av_packet_alloc()};
    AVStream *stream_ = nullptr;
    MediaTimeline timeline_;
    int64_t durationMs_ = 0;
    double counterClockwiseDegrees_ = 0;
    int64_t frameMs_ = 0;
    bool awaitingKeyframe_ = false;
    bool draining_ = false;
    bool frameWaiting_ = false;
};

}
