#include "VideoFrames.h"

#include <algorithm>

#include "../player/DisplayRotation.h"
#include "../player/KeyframeIndex.h"

namespace clip {

namespace {
constexpr int kDecoderThreads = 4;
constexpr int64_t kFirstStepBackMs = 500;
constexpr int64_t kUntimedFrameMs = 40;
}

VideoFrames::VideoFrames(const std::string &path) : input_(openInput(path)) {
    if (!input_) return;
    const AVCodec *decoder = nullptr;
    int index = av_find_best_stream(input_.get(), AVMEDIA_TYPE_VIDEO, -1, -1, &decoder, 0);
    if (index == AVERROR_STREAM_NOT_FOUND) status_ = ExportStatus::NothingToExport;
    if (index < 0) return;
    stream_ = input_->streams[index];
    readOnly(input_.get(), index);
    codec_.reset(avcodec_alloc_context3(decoder));
    avcodec_parameters_to_context(codec_.get(), stream_->codecpar);
    codec_->pkt_timebase = stream_->time_base;
    codec_->thread_count = kDecoderThreads;
    if (avcodec_open2(codec_.get(), decoder, nullptr) != 0) return;
    timeline_ = MediaTimeline(input_->start_time != AV_NOPTS_VALUE ? input_->start_time : 0);
    durationMs_ = input_->duration > 0 ? input_->duration / 1000 : 0;
    counterClockwiseDegrees_ = displayMatrixRotation(stream_);
    status_ = ExportStatus::Done;
}

void VideoFrames::startAt(int64_t positionMs) {
    for (int64_t back = 0; status_ == ExportStatus::Done; back = back == 0 ? kFirstStepBackMs : back * 2) {
        int64_t from = std::max<int64_t>(positionMs - back, 0);
        seekTo(from);
        frameWaiting_ = decodeNext();
        if ((frameWaiting_ && frameMs_ <= positionMs) || from == 0) return;
    }
}

bool VideoFrames::next() {
    if (frameWaiting_) {
        frameWaiting_ = false;
        return true;
    }
    return decodeNext();
}

AVRational VideoFrames::sampleAspectRatio() const {
    return av_guess_sample_aspect_ratio(input_.get(), stream_, frame_.get());
}

void VideoFrames::seekTo(int64_t positionMs) {
    int64_t micros = timeline_.streamMicros(positionMs);
    bool found = false;
    if (isMpegTs(input_.get())) {
        int64_t pts = av_rescale_q(micros, AVRational{1, AV_TIME_BASE}, stream_->time_base);
        auto keyframe = KeyframeIndex().findAtOrBefore(input_.get(), stream_->index, pts, [] { return false; });
        found = keyframe && av_seek_frame(input_.get(), stream_->index, keyframe->pos, AVSEEK_FLAG_BYTE) >= 0;
    }
    if (!found) av_seek_frame(input_.get(), -1, micros, AVSEEK_FLAG_BACKWARD);
    avcodec_flush_buffers(codec_.get());
    awaitingKeyframe_ = true;
    draining_ = false;
}

bool VideoFrames::decodeNext() {
    while (status_ == ExportStatus::Done) {
        int received = avcodec_receive_frame(codec_.get(), frame_.get());
        if (received == 0) {
            frameMs_ = positionOf(frame_.get());
            return true;
        }
        if (received == AVERROR_EOF || (draining_ && received != AVERROR(EAGAIN))) return false;
        feedDecoder();
    }
    return false;
}

void VideoFrames::feedDecoder() {
    int read = av_read_frame(input_.get(), packet_.get());
    if (read < 0) {
        if (!reachedCleanEnd(input_.get(), read)) status_ = ExportStatus::Unreadable;
        draining_ = true;
        avcodec_send_packet(codec_.get(), nullptr);
        return;
    }
    bool wanted = packet_->stream_index == stream_->index && (!awaitingKeyframe_ || (packet_->flags & AV_PKT_FLAG_KEY));
    if (wanted) {
        awaitingKeyframe_ = false;
        avcodec_send_packet(codec_.get(), packet_.get());
    }
    av_packet_unref(packet_.get());
}

int64_t VideoFrames::positionOf(const AVFrame *frame) const {
    int64_t ticks = frame->best_effort_timestamp;
    if (ticks == AV_NOPTS_VALUE) return frameMs_ + kUntimedFrameMs;
    return static_cast<int64_t>(timeline_.positionSeconds(ticks * av_q2d(stream_->time_base)) * 1000);
}

}
