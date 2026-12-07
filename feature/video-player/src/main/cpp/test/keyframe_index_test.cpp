#include "KeyframeIndex.h"

#include <cassert>
#include <cstdio>
#include <optional>

using clip::KeyframeEntry;
using clip::KeyframeIndex;

namespace {

struct OpenedFile {
    AVFormatContext *fmt = nullptr;
    int video = -1;
    AVStream *stream = nullptr;

    explicit OpenedFile(const char *path) {
        assert(avformat_open_input(&fmt, path, nullptr, nullptr) == 0);
        assert(avformat_find_stream_info(fmt, nullptr) >= 0);
        video = av_find_best_stream(fmt, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
        assert(video >= 0);
        stream = fmt->streams[video];
    }

    ~OpenedFile() { avformat_close_input(&fmt); }

    int64_t fileStartInVideoTicks() const { return av_rescale_q(fmt->start_time, AV_TIME_BASE_Q, stream->time_base); }

    int64_t videoTicksAfterStart(double seconds) const {
        return stream->start_time +
               av_rescale_q(static_cast<int64_t>(seconds * 1000000), AV_TIME_BASE_Q, stream->time_base);
    }

    bool firstVideoPacketAtIsKeyframe(int64_t pos, int64_t pts) {
        assert(av_seek_frame(fmt, video, pos, AVSEEK_FLAG_BYTE) >= 0);
        AVPacket *packet = av_packet_alloc();
        bool matches = false;
        while (av_read_frame(fmt, packet) >= 0) {
            bool isVideo = packet->stream_index == video;
            if (isVideo) matches = packet->pts == pts && (packet->flags & AV_PKT_FLAG_KEY);
            av_packet_unref(packet);
            if (isVideo) break;
        }
        av_packet_free(&packet);
        return matches;
    }
};

bool never() { return false; }

void theStartOfAFileWhoseSoundLeadsThePictureFindsTheFirstKeyframe(const char *path) {
    OpenedFile file(path);
    assert(file.fileStartInVideoTicks() < file.stream->start_time);

    KeyframeIndex index;
    std::optional<KeyframeEntry> key = index.findAtOrBefore(file.fmt, file.video, file.fileStartInVideoTicks(), never);

    assert(key.has_value());
    assert(key->pts == file.stream->start_time);
    assert(file.firstVideoPacketAtIsKeyframe(key->pos, key->pts));
}

void aTargetInsideTheFirstGroupOfPicturesFindsTheFirstKeyframe(const char *path) {
    OpenedFile file(path);
    KeyframeIndex index;
    std::optional<KeyframeEntry> key =
            index.findAtOrBefore(file.fmt, file.video, file.videoTicksAfterStart(0.5), never);

    assert(key.has_value());
    assert(key->pts == file.stream->start_time);
    assert(file.firstVideoPacketAtIsKeyframe(key->pos, key->pts));
}

void aTargetBetweenKeyframesFindsTheOneBeforeIt(const char *path) {
    OpenedFile file(path);
    KeyframeIndex index;
    std::optional<KeyframeEntry> key =
            index.findAtOrBefore(file.fmt, file.video, file.videoTicksAfterStart(2.5), never);

    assert(key.has_value());
    assert(key->pts == file.videoTicksAfterStart(2.0));
    assert(file.firstVideoPacketAtIsKeyframe(key->pos, key->pts));
}

}

int main(int argc, char **argv) {
    assert(argc == 2);
    theStartOfAFileWhoseSoundLeadsThePictureFindsTheFirstKeyframe(argv[1]);
    aTargetInsideTheFirstGroupOfPicturesFindsTheFirstKeyframe(argv[1]);
    aTargetBetweenKeyframesFindsTheOneBeforeIt(argv[1]);
    std::puts("KeyframeIndex tests: all passed");
    return 0;
}
