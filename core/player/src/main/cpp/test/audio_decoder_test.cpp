#include "AudioDecoder.h"

#include <cassert>
#include <cmath>
#include <cstdio>
#include <vector>

namespace {

constexpr int kRate = 48000;
constexpr int kChannels = 2;
const double kUpmixedSineRms = 4096.0 * M_SQRT1_2 * M_SQRT1_2;

std::vector<int16_t> decodeAll(const char *path) {
    AVFormatContext *fmt = nullptr;
    assert(avformat_open_input(&fmt, path, nullptr, nullptr) == 0);
    assert(avformat_find_stream_info(fmt, nullptr) >= 0);
    int audio = av_find_best_stream(fmt, AVMEDIA_TYPE_AUDIO, -1, -1, nullptr, 0);
    assert(audio >= 0);
    std::vector<int16_t> pcm;
    {
        clip::AudioDecoder decoder(kRate, kChannels);
        assert(decoder.open(fmt->streams[audio]));
        AVPacket *packet = av_packet_alloc();
        while (av_read_frame(fmt, packet) >= 0) {
            if (packet->stream_index == audio) {
                decoder.decode(packet, [&](const int16_t *data, int frames, double) {
                    pcm.insert(pcm.end(), data, data + static_cast<size_t>(frames) * kChannels);
                });
            }
            av_packet_unref(packet);
        }
        av_packet_free(&packet);
    }
    avformat_close_input(&fmt);
    return pcm;
}

double rms(const std::vector<int16_t> &pcm, int channel, double fromSeconds, double toSeconds) {
    size_t from = static_cast<size_t>(fromSeconds * kRate);
    size_t to = static_cast<size_t>(toSeconds * kRate);
    double sum = 0.0;
    for (size_t frame = from; frame < to; ++frame) {
        double sample = pcm[frame * kChannels + channel];
        sum += sample * sample;
    }
    return std::sqrt(sum / static_cast<double>(to - from));
}

void stereoSoundPlaysAfterTheChannelCountDrops(const char *path) {
    std::vector<int16_t> pcm = decodeAll(path);
    double seconds = static_cast<double>(pcm.size() / kChannels) / kRate;
    assert(seconds > 9.8 && seconds < 10.2);
    for (int channel = 0; channel < kChannels; ++channel) {
        assert(rms(pcm, channel, 1.0, 4.0) > 0.3 * kUpmixedSineRms);
        double stereo = rms(pcm, channel, 6.0, 9.0);
        assert(stereo > 0.8 * kUpmixedSineRms && stereo < 1.2 * kUpmixedSineRms);
    }
}

}

int main(int argc, char **argv) {
    assert(argc == 2);
    stereoSoundPlaysAfterTheChannelCountDrops(argv[1]);
    std::puts("audio_decoder_test: ok");
    return 0;
}
