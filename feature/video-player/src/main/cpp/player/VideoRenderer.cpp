#include "VideoRenderer.h"

#include <algorithm>
#include <chrono>

#include "PlayerLog.h"

namespace clip {

namespace {

NalCodec nalCodecOf(AVCodecID id) {
    switch (id) {
        case AV_CODEC_ID_H264: return NalCodec::H264;
        case AV_CODEC_ID_HEVC: return NalCodec::Hevc;
        default: return NalCodec::Other;
    }
}

bool sameFormat(const AVCodecParameters &a, const AVCodecParameters &b) {
    return a.codec_id == b.codec_id && a.profile == b.profile && a.format == b.format && a.width == b.width &&
           a.height == b.height;
}

}

VideoRenderer::VideoRenderer(Playback &playback, VideoWindow &window, const VideoSource &source)
    : playback_(playback),
      window_(window),
      source_(source),
      disposablePictures_(nalCodecOf(source.params->codec_id), source.params->extradata,
                          static_cast<size_t>(std::max(source.params->extradata_size, 0))),
      presenter_(playback, source.endMs),
      hw_(playback, presenter_, window),
      sw_(playback, presenter_, window) {}

void VideoRenderer::run() {
    while (playback_.running) {
        if (playback_.surfaceChanged.exchange(false)) reopenDecoder();
        if (!wantsFrames()) {
            playback_.wake.wait([this] { return !playback_.running || playback_.surfaceChanged || wantsFrames(); });
            continue;
        }
        std::optional<TaggedPacket> next = playback_.videoQueue.tryPop();
        if (!next) {
            playback_.wake.wait([this] {
                return !playback_.running || playback_.surfaceChanged || !playback_.videoQueue.empty();
            });
            continue;
        }
        process(*next);
    }
}

void VideoRenderer::inheritDecoderChoice(const VideoRenderer &previous) {
    if (!previous.hw_.disabled() || !sameFormat(*previous.source_.params, *source_.params)) return;
    LOGI("hw decoder produced no output for the previous file of the same format, starting with software decoding");
    hw_.disable();
}

void VideoRenderer::closeDecoder() {
    hw_.close();
    sw_.close();
}

void VideoRenderer::reopenDecoder() {
    closeDecoder();
    decoderReady_ = window_.present() && openDecoder();
    gate_ = DecoderGate{};
    if (decoderReady_) {
        int64_t renderedMs = playback_.positionMs.load();
        playback_.end->restore(playback_.seeks, renderedMs, std::max(source_.durationMs, renderedMs),
                               playback_.clock.get());
    }
    playback_.wake.notify();
}

bool VideoRenderer::openDecoder() {
    int codecRotation = source_.rotationDegrees - source_.viewRotationDegrees;
    if (hw_.open(source_.params, source_.timeBase, source_.annexB, codecRotation)) return true;
    return sw_.open(source_.params, source_.timeBase, source_.rotationDegrees);
}

bool VideoRenderer::wantsFrames() const {
    return decoderReady_ && (playback_.playing || presenter_.landingPending());
}

void VideoRenderer::process(TaggedPacket tagged) {
    std::optional<PacketAdmission> admission = admit(tagged);
    if (!admission) {
        av_packet_free(&tagged.packet);
        return;
    }
    prepare(tagged.generation, *admission);
    if (tagged.packet != nullptr && skipsDisposable(tagged.packet)) {
        ++presenter_.work().disposableSkipped;
        av_packet_free(&tagged.packet);
        return;
    }
    feed(tagged.packet, tagged.generation);
}

std::optional<PacketAdmission> VideoRenderer::admit(const TaggedPacket &tagged) {
    if (presenter_.isStale(tagged.generation)) return std::nullopt;
    bool keyframe = tagged.packet != nullptr && (tagged.packet->flags & AV_PKT_FLAG_KEY);
    PacketAdmission admission = gate_.admit(tagged.generation, keyframe);
    if (admission == PacketAdmission::Drop) return std::nullopt;
    return admission;
}

void VideoRenderer::prepare(uint64_t generation, PacketAdmission admission) {
    if (!presenter_.isLanding(generation)) {
        presenter_.beginLanding(generation);
        sw_.dropHeld();
    }
    if (admission == PacketAdmission::FlushThenFeed) flushDecoders();
}

void VideoRenderer::flushDecoders() {
    auto flushStart = std::chrono::steady_clock::now();
    hw_.flush();
    sw_.flush();
    presenter_.work().flush += std::chrono::steady_clock::now() - flushStart;
}

bool VideoRenderer::skipsDisposable(const AVPacket *packet) const {
    if (!presenter_.landingPending() || packet->pts == AV_NOPTS_VALUE) return false;
    double position = playback_.timeline.positionSeconds(packet->pts * av_q2d(source_.timeBase));
    return presenter_.neverDraws(position) &&
           disposablePictures_.matches(packet->data, static_cast<size_t>(packet->size));
}

void VideoRenderer::feed(AVPacket *packet, uint64_t generation) {
    if (!hw_.active()) {
        sw_.decode(packet, generation);
    } else if (packet == nullptr) {
        hw_.endStream(generation);
    } else {
        hw_.decode(packet, generation);
    }
}

}
