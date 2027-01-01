#pragma once

#include <memory>
#include <string>
#include <utility>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libswscale/swscale.h>
}

#include "../player/PlayableFormats.h"

namespace clip {

template <typename T, void (*Release)(T **)>
struct ReleasedBy {
    void operator()(T *held) const { Release(&held); }
};

struct ScalerRelease {
    void operator()(SwsContext *held) const { sws_freeContext(held); }
};

using InputPtr = std::unique_ptr<AVFormatContext, ReleasedBy<AVFormatContext, avformat_close_input>>;
using CodecPtr = std::unique_ptr<AVCodecContext, ReleasedBy<AVCodecContext, avcodec_free_context>>;
using FramePtr = std::unique_ptr<AVFrame, ReleasedBy<AVFrame, av_frame_free>>;
using PacketPtr = std::unique_ptr<AVPacket, ReleasedBy<AVPacket, av_packet_free>>;
using ScalerPtr = std::unique_ptr<SwsContext, ScalerRelease>;

inline InputPtr openInput(const std::string &path) {
    AVDictionary *options = nullptr;
    if (av_dict_set(&options, "format_whitelist", kPlayableFormats, 0) < 0) return nullptr;
    AVFormatContext *opened = nullptr;
    int result = avformat_open_input(&opened, path.c_str(), nullptr, &options);
    av_dict_free(&options);
    if (result != 0) return nullptr;
    InputPtr input(opened);
    return avformat_find_stream_info(opened, nullptr) >= 0 ? std::move(input) : nullptr;
}

inline void readOnly(AVFormatContext *input, int streamIndex) {
    for (unsigned i = 0; i < input->nb_streams; ++i) {
        if (static_cast<int>(i) != streamIndex) input->streams[i]->discard = AVDISCARD_ALL;
    }
}

inline bool reachedCleanEnd(const AVFormatContext *input, int readResult) {
    return readResult == AVERROR_EOF && (input->pb == nullptr || input->pb->error >= 0 || input->pb->error == AVERROR_EOF);
}

}
