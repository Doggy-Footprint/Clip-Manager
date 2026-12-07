#include "AudioDecoder.h"

extern "C" {
#include <libavutil/channel_layout.h>
}

namespace clip {

AudioDecoder::AudioDecoder(int outSampleRate, int outChannels)
    : outSampleRate_(outSampleRate), outChannels_(outChannels), frame_(av_frame_alloc()) {
    av_channel_layout_default(&outLayout_, outChannels);
}

AudioDecoder::~AudioDecoder() {
    close();
    av_frame_free(&frame_);
    av_channel_layout_uninit(&outLayout_);
}

bool AudioDecoder::open(const AVStream *stream) {
    close();
    const AVCodec *codec = avcodec_find_decoder(stream->codecpar->codec_id);
    if (codec == nullptr) return false;
    context_ = avcodec_alloc_context3(codec);
    if (context_ == nullptr) return false;
    avcodec_parameters_to_context(context_, stream->codecpar);
    context_->pkt_timebase = stream->time_base;
    if (avcodec_open2(context_, codec, nullptr) != 0) {
        close();
        return false;
    }
    timeBase_ = stream->time_base;
    return true;
}

bool AudioDecoder::convertsFrom(const AVFrame *frame) {
    if (swr_ != nullptr && frame->format == inFormat_ && frame->sample_rate == inSampleRate_ &&
        av_channel_layout_compare(&frame->ch_layout, &inLayout_) == 0) {
        return true;
    }
    swr_free(&swr_);
    av_channel_layout_uninit(&inLayout_);
    swr_alloc_set_opts2(&swr_, &outLayout_, AV_SAMPLE_FMT_S16, outSampleRate_, &frame->ch_layout,
                        static_cast<AVSampleFormat>(frame->format), frame->sample_rate, 0, nullptr);
    if (swr_ == nullptr || swr_init(swr_) < 0) {
        swr_free(&swr_);
        return false;
    }
    av_channel_layout_copy(&inLayout_, &frame->ch_layout);
    inFormat_ = frame->format;
    inSampleRate_ = frame->sample_rate;
    return true;
}

void AudioDecoder::flush() {
    if (context_ != nullptr) avcodec_flush_buffers(context_);
}

void AudioDecoder::decode(const AVPacket *packet, const Sink &sink) {
    if (context_ == nullptr) return;
    avcodec_send_packet(context_, packet);
    while (avcodec_receive_frame(context_, frame_) == 0) {
        if (!convertsFrom(frame_)) {
            av_frame_unref(frame_);
            continue;
        }
        int capacity = swr_get_out_samples(swr_, frame_->nb_samples);
        pcm_.resize(static_cast<size_t>(capacity) * outChannels_);
        auto *out = reinterpret_cast<uint8_t *>(pcm_.data());
        int converted = swr_convert(swr_, &out, capacity, const_cast<const uint8_t **>(frame_->extended_data),
                                    frame_->nb_samples);
        double pts = frame_->pts == AV_NOPTS_VALUE ? 0.0 : frame_->pts * av_q2d(timeBase_);
        av_frame_unref(frame_);
        if (converted > 0) sink(pcm_.data(), converted, pts);
    }
}

void AudioDecoder::close() {
    if (context_ != nullptr) avcodec_free_context(&context_);
    swr_free(&swr_);
    av_channel_layout_uninit(&inLayout_);
}

}
