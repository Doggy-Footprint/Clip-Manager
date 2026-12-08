#include "Demuxer.h"

#include <chrono>
#include <cstring>
#include <optional>

#include "PlayerLog.h"

namespace clip {

namespace {
constexpr size_t kMaxQueuedPackets = 256;
}

bool isMpegTs(const AVFormatContext *fmt) {
    return fmt->iformat && fmt->iformat->name && std::strstr(fmt->iformat->name, "mpegts");
}

Demuxer::Demuxer(Playback &playback, AVFormatContext *fmt, int videoStream, bool hasAudio, const TrackTable &tracks,
                 SubtitleDecoders &subtitles, SubtitleCues &cues)
    : playback_(playback),
      fmt_(fmt),
      videoStream_(videoStream),
      videoTimeBase_(fmt->streams[videoStream]->time_base),
      isMpegTs_(isMpegTs(fmt)),
      hasAudio_(hasAudio),
      tracks_(tracks),
      subtitles_(subtitles),
      cues_(cues),
      start_(videoTimeBase_) {}

void Demuxer::run() {
    while (playback_.running) {
        auto request = playback_.seeks.take();
        if (request) {
            executeSeek(*request);
            generation_ = request->generation;
            endOfStreamQueued_ = false;
            playback_.wake.notify();
            continue;
        }
        if (endOfStreamQueued_ || queuesFull()) {
            waitForRoom();
            continue;
        }
        readPacket();
    }
}

void Demuxer::executeSeek(const SeekRequest &request) {
    playback_.seekStart = std::chrono::steady_clock::now();
    bool seeked = false;
    if (isMpegTs_) {
        int64_t targetPts = av_rescale_q(playback_.timeline.streamMicros(request.positionMs),
                                         AVRational{1, AV_TIME_BASE}, videoTimeBase_);
        auto keyframe = keyframes_.findAtOrBefore(fmt_, videoStream_, targetPts, [&] {
            return !playback_.running || playback_.seeks.isStale(request.generation);
        });
        if (playback_.seeks.isStale(request.generation)) return;
        if (keyframe) {
            seeked = av_seek_frame(fmt_, videoStream_, keyframe->pos, AVSEEK_FLAG_BYTE) >= 0;
        }
    }
    if (!seeked) {
        av_seek_frame(fmt_, -1, playback_.timeline.streamMicros(request.positionMs), AVSEEK_FLAG_BACKWARD);
    }
    keyframes_.breakRun();
    start_.restart(request.mode == SeekMode::Exact
                           ? std::optional<int64_t>(playback_.timeline.streamMicros(request.positionMs))
                           : std::nullopt);
    playback_.videoQueue.flush();
    playback_.audioQueue.flush();
    playback_.pendingImmediateFrame = true;
    LOGI("seek executed generation=%llu positionMs=%lld prepare_ms=%lld",
         static_cast<unsigned long long>(request.generation), static_cast<long long>(request.positionMs),
         static_cast<long long>(std::chrono::duration_cast<std::chrono::milliseconds>(
                 std::chrono::steady_clock::now() - playback_.seekStart).count()));
}

bool Demuxer::queuesFull() const {
    return playback_.videoQueue.size() >= kMaxQueuedPackets || playback_.audioQueue.size() >= kMaxQueuedPackets;
}

void Demuxer::waitForRoom() {
    playback_.wake.wait([&] {
        return !playback_.running || playback_.seeks.hasPending() || (!endOfStreamQueued_ && !queuesFull());
    });
}

void Demuxer::readPacket() {
    AVPacket *packet = av_packet_alloc();
    int ret = av_read_frame(fmt_, packet);
    if (ret < 0) {
        av_packet_free(&packet);
        endStream(ret);
        return;
    }
    route(packet);
}

void Demuxer::endStream(int readResult) {
    if (readResult != AVERROR_EOF) LOGW("demux read failed rc=%d, ending the stream", readResult);
    playback_.videoQueue.push(nullptr, generation_);
    if (hasAudio_) playback_.audioQueue.push(nullptr, generation_);
    endOfStreamQueued_ = true;
}

void Demuxer::route(AVPacket *packet) {
    switch (tracks_.route(packet->stream_index)) {
        case PacketRoute::Video:
            routeVideo(packet);
            return;
        case PacketRoute::Audio:
            routeAudio(packet);
            return;
        case PacketRoute::Subtitle:
            subtitles_.decode(packet, &cues_);
            av_packet_free(&packet);
            return;
        case PacketRoute::Drop:
            av_packet_free(&packet);
            return;
    }
}

void Demuxer::routeVideo(AVPacket *packet) {
    if (isMpegTs_) keyframes_.record(packet);
    if (!start_.admitVideo(packet->flags & AV_PKT_FLAG_KEY, packet->pts, packet->dts)) {
        av_packet_free(&packet);
        return;
    }
    playback_.videoQueue.push(packet, generation_);
}

void Demuxer::routeAudio(AVPacket *packet) {
    if (!start_.admitAudio(packet->pts, fmt_->streams[packet->stream_index]->time_base)) {
        av_packet_free(&packet);
        return;
    }
    playback_.audioQueue.push(packet, generation_);
}

}
