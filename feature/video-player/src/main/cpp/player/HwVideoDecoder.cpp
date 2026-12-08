#include "HwVideoDecoder.h"

#include <algorithm>
#include <chrono>
#include <cstring>
#include <optional>

#include "CodecMap.h"
#include "PlayerLog.h"

namespace clip {

namespace {

constexpr int64_t kWaitUs = 10000;

std::optional<int64_t> microsOf(int64_t ticks, AVRational timeBase) {
    if (ticks == AV_NOPTS_VALUE) return std::nullopt;
    return av_rescale_q(ticks, timeBase, AVRational{1, 1000000});
}

}

bool HwVideoDecoder::open(const AVCodecParameters *params, AVRational timeBase, bool annexB, int rotationDegrees) {
    timeBase_ = timeBase;
    watchdog_.reset();
    streamEnded_ = false;
    heldOutput_ = -1;
    timestamps_.flush();
    AVCodecID id = params->codec_id;
    const char *mime = mediaCodecMimeFor(id);
    if (!mime || disabled_) return false;
    if ((id == AV_CODEC_ID_H264 || id == AV_CODEC_ID_HEVC) && !annexB) openBitstreamFilter(params);
    startCodec(mime, params, rotationDegrees);
    if (!codec_ && bsf_) {
        av_bsf_free(&bsf_);
        bsf_ = nullptr;
    }
    return codec_ != nullptr;
}

void HwVideoDecoder::openBitstreamFilter(const AVCodecParameters *params) {
    const char *name = params->codec_id == AV_CODEC_ID_H264 ? "h264_mp4toannexb" : "hevc_mp4toannexb";
    const AVBitStreamFilter *filter = av_bsf_get_by_name(name);
    if (filter && av_bsf_alloc(filter, &bsf_) == 0) {
        avcodec_parameters_copy(bsf_->par_in, params);
        if (av_bsf_init(bsf_) != 0) {
            av_bsf_free(&bsf_);
            bsf_ = nullptr;
        }
    }
}

void HwVideoDecoder::startCodec(const char *mime, const AVCodecParameters *params, int rotationDegrees) {
    AVCodecID id = params->codec_id;
    AMediaFormat *format = AMediaFormat_new();
    AMediaFormat_setString(format, AMEDIAFORMAT_KEY_MIME, mime);
    AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_WIDTH, params->width);
    AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_HEIGHT, params->height);
    if (rotationDegrees != 0) AMediaFormat_setInt32(format, "rotation-degrees", rotationDegrees);
    if (id != AV_CODEC_ID_H264 && id != AV_CODEC_ID_HEVC && params->extradata_size > 0) {
        AMediaFormat_setBuffer(format, "csd-0", params->extradata, params->extradata_size);
    }
    codec_ = AMediaCodec_createDecoderByType(mime);
    if (codec_) {
        window_.use([&](ANativeWindow *window) {
            media_status_t status = AMediaCodec_configure(codec_, format, window, nullptr, 0);
            if (status == AMEDIA_OK && AMediaCodec_start(codec_) == AMEDIA_OK) return;
            AMediaCodec_delete(codec_);
            codec_ = nullptr;
        });
    }
    AMediaFormat_delete(format);
}

void HwVideoDecoder::flush() {
    if (codec_) AMediaCodec_flush(codec_);
    streamEnded_ = false;
    heldOutput_ = -1;
    timestamps_.flush();
}

void HwVideoDecoder::decode(AVPacket *packet, uint64_t generation) {
    if (bsf_) {
        av_bsf_send_packet(bsf_, packet);
        av_packet_free(&packet);
        AVPacket *filtered = av_packet_alloc();
        while (av_bsf_receive_packet(bsf_, filtered) == 0) {
            feedAndDrain(filtered, generation);
            av_packet_unref(filtered);
        }
        av_packet_free(&filtered);
    } else {
        feedAndDrain(packet, generation);
        av_packet_free(&packet);
    }
}

void HwVideoDecoder::endStream(uint64_t generation) {
    feedAndDrain(nullptr, generation);
    while (!streamEnded_ && presenter_.awaitFrameDemand(generation)) drainOutput(generation, kWaitUs);
    std::optional<double> heldPts = streamEnded_ ? presenter_.takeHeldAtEnd() : std::nullopt;
    if (heldPts && !presenter_.isStale(generation)) {
        releaseOutput(heldOutput_, true);
        heldOutput_ = -1;
        presenter_.land(*heldPts, generation, VideoDecoderKind::Hardware);
    }
    releaseHeldOutput();
    if (streamEnded_) presenter_.videoEnded(generation);
}

void HwVideoDecoder::close() {
    if (codec_) {
        AMediaCodec_stop(codec_);
        AMediaCodec_delete(codec_);
        codec_ = nullptr;
    }
    if (bsf_) av_bsf_free(&bsf_);
}

void HwVideoDecoder::feedAndDrain(AVPacket *packet, uint64_t generation) {
    watchdog_.beginFeed();
    bool queued = false;
    while (true) {
        if (presenter_.abandoned(generation)) return;
        watchdog_.account();
        if (stalled()) return;
        bool moved = !queued && queueInput(packet);
        if (moved) {
            queued = true;
            watchdog_.inputQueued();
        }
        if (!presenter_.awaitFrameDemand(generation)) return;
        moved = drainReadyOutputs(generation) || moved;
        if (!moved || !watchdog_.hasOutput()) drainOutput(generation, kWaitUs);
        if (queued) break;
    }
    watchdog_.account();
    stalled();
}

bool HwVideoDecoder::queueInput(AVPacket *packet) {
    ssize_t inputIndex = dequeueInput(0);
    if (inputIndex < 0) return false;
    if (packet == nullptr) {
        AMediaCodec_queueInputBuffer(codec_, inputIndex, 0, 0, 0, AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM);
    } else {
        size_t bufferSize = 0;
        uint8_t *buffer = AMediaCodec_getInputBuffer(codec_, inputIndex, &bufferSize);
        size_t copySize = std::min(static_cast<size_t>(packet->size), bufferSize);
        std::memcpy(buffer, packet->data, copySize);
        int64_t ptsUs = timestamps_.input(microsOf(packet->pts, timeBase_), microsOf(packet->dts, timeBase_));
        AMediaCodec_queueInputBuffer(codec_, inputIndex, 0, copySize, ptsUs, 0);
    }
    LandingWork &work = presenter_.work();
    ++work.inputsQueued;
    work.maxInFlight = std::max(work.maxInFlight, work.inputsQueued - work.outputsDequeued);
    return true;
}

ssize_t HwVideoDecoder::dequeueInput(int64_t timeoutUs) {
    auto start = std::chrono::steady_clock::now();
    ssize_t index = AMediaCodec_dequeueInputBuffer(codec_, timeoutUs);
    LandingWork &work = presenter_.work();
    work.inputWait += std::chrono::steady_clock::now() - start;
    if (index == AMEDIACODEC_INFO_TRY_AGAIN_LATER && timeoutUs > 0) ++work.inputTimeouts;
    return index;
}

ssize_t HwVideoDecoder::dequeueOutput(AMediaCodecBufferInfo *info, int64_t timeoutUs) {
    auto start = std::chrono::steady_clock::now();
    ssize_t index = AMediaCodec_dequeueOutputBuffer(codec_, info, timeoutUs);
    LandingWork &work = presenter_.work();
    work.outputWait += std::chrono::steady_clock::now() - start;
    if (index == AMEDIACODEC_INFO_TRY_AGAIN_LATER && timeoutUs > 0) ++work.outputTimeouts;
    if (index >= 0) ++work.outputsDequeued;
    return index;
}

void HwVideoDecoder::releaseOutput(ssize_t index, bool render) {
    if (!render) ++presenter_.work().outputsUnrendered;
    AMediaCodec_releaseOutputBuffer(codec_, index, render);
}

bool HwVideoDecoder::drainOutput(uint64_t generation, int64_t timeoutUs) {
    AMediaCodecBufferInfo info;
    ssize_t outputIndex = dequeueOutput(&info, timeoutUs);
    if (outputIndex == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) watchdog_.outputSeen();
    if (outputIndex < 0) {
        return outputIndex == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED ||
               outputIndex == AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED;
    }
    watchdog_.outputSeen();
    if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) {
        streamEnded_ = true;
        if (info.size == 0) {
            releaseOutput(outputIndex, false);
            return true;
        }
    }
    double pts = playback_.timeline.positionSeconds(timestamps_.output(info.presentationTimeUs) / 1000000.0);
    present(outputIndex, pts, generation);
    return true;
}

bool HwVideoDecoder::drainReadyOutputs(uint64_t generation) {
    bool drained = false;
    while (drainOutput(generation, 0)) {
        drained = true;
        if (!presenter_.landingPending()) break;
    }
    return drained;
}

void HwVideoDecoder::present(ssize_t index, double positionSeconds, uint64_t generation) {
    if (presenter_.isStale(generation)) {
        releaseOutput(index, false);
        return;
    }
    switch (presenter_.fate(positionSeconds, generation)) {
        case FrameFate::Hold:
            releaseHeldOutput();
            heldOutput_ = index;
            presenter_.hold(generation);
            return;
        case FrameFate::Land:
            releaseHeldOutput();
            presenter_.land(positionSeconds, generation, VideoDecoderKind::Hardware);
            releaseOutput(index, true);
            return;
        case FrameFate::Show:
            presenter_.show(positionSeconds, generation);
            releaseOutput(index, true);
            return;
        case FrameFate::Drop:
            releaseOutput(index, false);
            return;
    }
}

void HwVideoDecoder::releaseHeldOutput() {
    if (heldOutput_ < 0) return;
    releaseOutput(heldOutput_, false);
    heldOutput_ = -1;
}

bool HwVideoDecoder::stalled() {
    if (!watchdog_.stalled()) return false;
    LOGI("hw decoder produced no output, falling back to software decoding");
    disabled_ = true;
    playback_.surfaceChanged = true;
    return true;
}

}
