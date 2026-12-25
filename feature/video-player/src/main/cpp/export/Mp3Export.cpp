#include <algorithm>
#include <vector>

#include "../player/AudioDecoder.h"
#include "Export.h"
#include "MediaOutput.h"

namespace clip {

namespace {

constexpr int kMostChannels = 2;
constexpr int kVariableBitRateQuality = 2;
constexpr int kMp3SampleRates[] = {48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000};

int mp3SampleRateFor(int sampleRate) {
    int chosen = kMp3SampleRates[0];
    for (int rate : kMp3SampleRates) {
        if (rate == sampleRate || (sampleRate > kMp3SampleRates[0] && sampleRate % rate == 0)) return rate;
        if (rate > sampleRate) chosen = rate;
    }
    return chosen;
}

class Mp3Writer {
public:
    Mp3Writer(const std::string &target, int sampleRate, int channels)
        : output_(target, "mp3", "libmp3lame"), sampleRate_(sampleRate), channels_(channels) {}

    bool start() {
        if (AVCodecContext *encoder = output_.encoder()) {
            encoder->sample_rate = sampleRate_;
            encoder->sample_fmt = AV_SAMPLE_FMT_S16P;
            encoder->time_base = AVRational{1, sampleRate_};
            encoder->flags |= AV_CODEC_FLAG_QSCALE;
            encoder->global_quality = kVariableBitRateQuality * FF_QP2LAMBDA;
            av_channel_layout_default(&encoder->ch_layout, channels_);
        }
        return output_.start();
    }

    bool add(const int16_t *pcm, int frames) {
        pending_.insert(pending_.end(), pcm, pcm + static_cast<size_t>(frames) * channels_);
        size_t block = static_cast<size_t>(output_.encoder()->frame_size) * channels_;
        size_t taken = 0;
        for (; pending_.size() - taken >= block; taken += block) {
            if (!encode(&pending_[taken], block / channels_)) return false;
        }
        pending_.erase(pending_.begin(), pending_.begin() + static_cast<ptrdiff_t>(taken));
        return true;
    }

    ExportStatus finish() {
        if (!pending_.empty() && !encode(pending_.data(), pending_.size() / channels_)) return output_.status();
        return output_.finish();
    }

    ExportStatus status() const { return output_.status(); }
    bool hasSound() const { return written_ > 0 || !pending_.empty(); }

private:
    bool encode(const int16_t *pcm, size_t frames) {
        FramePtr block(av_frame_alloc());
        block->nb_samples = static_cast<int>(frames);
        block->format = AV_SAMPLE_FMT_S16P;
        block->sample_rate = sampleRate_;
        block->pts = written_;
        av_channel_layout_default(&block->ch_layout, channels_);
        if (av_frame_get_buffer(block.get(), 0) < 0) return false;
        for (int channel = 0; channel < channels_; ++channel) {
            auto *plane = reinterpret_cast<int16_t *>(block->data[channel]);
            for (size_t i = 0; i < frames; ++i) plane[i] = pcm[i * channels_ + channel];
        }
        written_ += static_cast<int64_t>(frames);
        return output_.write(block.get());
    }

    MediaOutput output_;
    int sampleRate_;
    int channels_;
    int64_t written_ = 0;
    std::vector<int16_t> pending_;
};

int chooseAudio(AVFormatContext *input, int wanted) {
    bool exists = wanted >= 0 && wanted < static_cast<int>(input->nb_streams) &&
                  input->streams[wanted]->codecpar->codec_type == AVMEDIA_TYPE_AUDIO;
    if (exists) return wanted;
    const AVCodec *decoder = nullptr;
    return av_find_best_stream(input, AVMEDIA_TYPE_AUDIO, -1, -1, &decoder, 0);
}

double playedFraction(const AVFormatContext *input, const AVStream *stream, const AVPacket *packet) {
    if (input->duration <= 0 || packet->pts == AV_NOPTS_VALUE) return 0;
    int64_t origin = input->start_time != AV_NOPTS_VALUE ? input->start_time : 0;
    double playedMicros = packet->pts * av_q2d(stream->time_base) * AV_TIME_BASE - origin;
    return std::clamp(playedMicros / input->duration, 0.0, 1.0);
}

}

ExportStatus exportMp3(const std::string &source, int audioStream, const std::string &target,
                       const KeepGoing &keepGoing) {
    InputPtr input = openInput(source);
    if (!input) return ExportStatus::Unreadable;
    int index = chooseAudio(input.get(), audioStream);
    if (index == AVERROR_STREAM_NOT_FOUND) return ExportStatus::NothingToExport;
    if (index < 0) return ExportStatus::Unreadable;
    readOnly(input.get(), index);
    const AVStream *stream = input->streams[index];
    int channels = stream->codecpar->ch_layout.nb_channels == 1 ? 1 : kMostChannels;
    int sampleRate = mp3SampleRateFor(stream->codecpar->sample_rate);
    AudioDecoder decoder(sampleRate, channels);
    if (!decoder.open(stream)) return ExportStatus::Unreadable;

    Mp3Writer writer(target, sampleRate, channels);
    if (!writer.start()) return writer.status();
    bool writing = true;
    auto encode = [&](const int16_t *pcm, int frames, double) { writing = writing && writer.add(pcm, frames); };
    PacketPtr packet(av_packet_alloc());
    double fraction = 0;
    int read = 0;
    while (writing && (read = av_read_frame(input.get(), packet.get())) >= 0) {
        if (packet->stream_index == index) {
            fraction = std::max(fraction, playedFraction(input.get(), stream, packet.get()));
            decoder.decode(packet.get(), encode);
        }
        av_packet_unref(packet.get());
        if (!keepGoing(fraction)) return ExportStatus::Cancelled;
    }
    if (writing && !reachedCleanEnd(input.get(), read)) return ExportStatus::Unreadable;
    decoder.decode(nullptr, encode);
    if (!writing) return writer.status();
    return writer.hasSound() ? writer.finish() : ExportStatus::Unreadable;
}

}
