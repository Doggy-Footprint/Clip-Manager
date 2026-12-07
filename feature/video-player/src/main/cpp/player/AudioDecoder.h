#pragma once

#include <cstdint>
#include <functional>
#include <vector>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libswresample/swresample.h>
}

namespace clip {

class AudioDecoder {
public:
    using Sink = std::function<void(const int16_t *pcm, int frames, double ptsSeconds)>;

    AudioDecoder(int outSampleRate, int outChannels);
    AudioDecoder(const AudioDecoder &) = delete;
    AudioDecoder &operator=(const AudioDecoder &) = delete;
    ~AudioDecoder();

    bool open(const AVStream *stream);
    void flush();
    void decode(const AVPacket *packet, const Sink &sink);

private:
    bool convertsFrom(const AVFrame *frame);
    void close();

    int outSampleRate_;
    int outChannels_;
    AVChannelLayout outLayout_{};
    AVRational timeBase_{1, 1};
    AVCodecContext *context_ = nullptr;
    SwrContext *swr_ = nullptr;
    AVChannelLayout inLayout_{};
    int inFormat_ = AV_SAMPLE_FMT_NONE;
    int inSampleRate_ = 0;
    AVFrame *frame_ = nullptr;
    std::vector<int16_t> pcm_;
};

}
