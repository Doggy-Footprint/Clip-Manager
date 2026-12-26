#pragma once

#include <cstdint>
#include <map>
#include <optional>
#include <string>
#include <vector>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
}

#include "SubtitleCues.h"
#include "Tracks.h"

namespace clip {

std::vector<StreamInfo> probeStreams(const AVFormatContext *fmt);

bool canShow(AVCodecID video);

int64_t lengthMs(const AVFormatContext *fmt);

std::optional<int64_t> videoLengthMs(const std::string &path);

class SubtitleDecoders {
public:
    SubtitleDecoders() = default;
    SubtitleDecoders(const SubtitleDecoders &) = delete;
    SubtitleDecoders &operator=(const SubtitleDecoders &) = delete;
    ~SubtitleDecoders() { close(); }

    void open(const AVFormatContext *fmt, const TrackTable &tracks);
    void decode(const AVPacket *packet, SubtitleCues *cues);
    void close();

private:
    struct Decoder {
        AVCodecContext *context;
        AVRational timeBase;
    };
    std::map<int, Decoder> decoders_;
};

}
