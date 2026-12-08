#include "SwVideoDecoder.h"

#include <optional>

#include "PlayerLog.h"

namespace clip {

SwVideoDecoder::SwVideoDecoder(Playback &playback, FramePresenter &presenter, VideoWindow &window)
    : playback_(playback), presenter_(presenter), window_(window), frame_(av_frame_alloc()), held_(av_frame_alloc()) {}

SwVideoDecoder::~SwVideoDecoder() {
    av_frame_free(&held_);
    if (frame_) av_frame_free(&frame_);
}

bool SwVideoDecoder::open(const AVCodecParameters *params, AVRational timeBase, int rotationDegrees) {
    timeBase_ = timeBase;
    rotationDegrees_ = rotationDegrees;
    const AVCodec *codec = avcodec_find_decoder(params->codec_id);
    if (!codec) return false;
    context_ = avcodec_alloc_context3(codec);
    avcodec_parameters_to_context(context_, params);
    if (avcodec_open2(context_, codec, nullptr) != 0) {
        avcodec_free_context(&context_);
        return false;
    }
    return true;
}

void SwVideoDecoder::flush() {
    if (context_) avcodec_flush_buffers(context_);
}

void SwVideoDecoder::dropHeld() { av_frame_unref(held_); }

void SwVideoDecoder::decode(AVPacket *packet, uint64_t generation) {
    avcodec_send_packet(context_, packet);
    av_packet_free(&packet);
    int received = 0;
    while (presenter_.awaitFrameDemand(generation) && (received = avcodec_receive_frame(context_, frame_)) == 0) {
        if (presenter_.isStale(generation)) {
            av_frame_unref(frame_);
            continue;
        }
        ++presenter_.work().framesDecoded;
        present(positionOf(frame_), generation);
        av_frame_unref(frame_);
    }
    if (received == AVERROR_EOF) endStream(generation);
}

void SwVideoDecoder::close() {
    if (context_) avcodec_free_context(&context_);
    if (sws_) {
        sws_freeContext(sws_);
        sws_ = nullptr;
    }
}

double SwVideoDecoder::positionOf(const AVFrame *frame) const {
    int64_t ticks = frame->best_effort_timestamp;
    return ticks == AV_NOPTS_VALUE ? playback_.clock.get()
                                   : playback_.timeline.positionSeconds(ticks * av_q2d(timeBase_));
}

void SwVideoDecoder::present(double positionSeconds, uint64_t generation) {
    switch (presenter_.fate(positionSeconds, generation)) {
        case FrameFate::Hold:
            ++presenter_.work().framesHeld;
            presenter_.hold(generation);
            av_frame_unref(held_);
            av_frame_move_ref(held_, frame_);
            return;
        case FrameFate::Land:
            av_frame_unref(held_);
            render(frame_);
            presenter_.land(positionSeconds, generation, VideoDecoderKind::Software);
            return;
        case FrameFate::Show:
            render(frame_);
            presenter_.show(positionSeconds, generation);
            return;
        case FrameFate::Drop:
            return;
    }
}

void SwVideoDecoder::endStream(uint64_t generation) {
    std::optional<double> heldPts = presenter_.takeHeldAtEnd();
    if (heldPts && !presenter_.isStale(generation)) {
        render(held_);
        presenter_.land(*heldPts, generation, VideoDecoderKind::Software);
    }
    av_frame_unref(held_);
    presenter_.videoEnded(generation);
}

void SwVideoDecoder::render(const AVFrame *frame) {
    window_.use([&](ANativeWindow *window) {
        if (!window) return;
        ANativeWindow_setBuffersGeometry(window, frame->width, frame->height, WINDOW_FORMAT_RGBA_8888);
        VideoWindow::rotateBuffers(window, rotationDegrees_);
        ANativeWindow_Buffer buffer;
        int32_t locked = ANativeWindow_lock(window, &buffer, nullptr);
        if (locked != 0) {
            LOGW("ANativeWindow_lock failed rc=%d frame=%dx%d", locked, frame->width, frame->height);
            return;
        }
        sws_ = sws_getCachedContext(sws_, frame->width, frame->height, static_cast<AVPixelFormat>(frame->format),
                                     frame->width, frame->height, AV_PIX_FMT_RGBA, SWS_BILINEAR, nullptr, nullptr,
                                     nullptr);
        uint8_t *dst[4] = {static_cast<uint8_t *>(buffer.bits), nullptr, nullptr, nullptr};
        int dstStride[4] = {buffer.stride * 4, 0, 0, 0};
        sws_scale(sws_, frame->data, frame->linesize, 0, frame->height, dst, dstStride);
        ANativeWindow_unlockAndPost(window);
    });
}

}
