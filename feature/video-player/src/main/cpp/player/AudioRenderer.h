#pragma once

#include <jni.h>

#include <cstdint>
#include <optional>
#include <vector>

extern "C" {
#include <libavformat/avformat.h>
}

#include "AudioDecoder.h"
#include "AudioOutput.h"
#include "AudioWriter.h"
#include "DecoderGate.h"
#include "PacketQueue.h"
#include "Playback.h"
#include "PlaybackEnd.h"
#include "TimeStretch.h"
#include "Tracks.h"

namespace clip {

class AudioRenderer {
public:
    AudioRenderer(Playback &playback, AudioOutput &output, AudioTrackSelector &track, JavaVM *vm,
                  const AVFormatContext *fmt, int sampleRate);
    AudioRenderer(const AudioRenderer &) = delete;
    AudioRenderer &operator=(const AudioRenderer &) = delete;

    void run();

private:
    void process(TaggedPacket tagged);
    void openTrack(int streamIndex);
    void play(const int16_t *pcm, int frames, double ptsSeconds, uint64_t generation);
    void write(int frames, double mediaStart, double speed, uint64_t generation);
    void logStretch(double speed, int inFrames, int outFrames);

    Playback &playback_;
    AudioOutput &output_;
    AudioTrackSelector &track_;
    JavaVM *vm_;
    const AVFormatContext *fmt_;
    int sampleRate_;
    AudioWriter<AudioOutput> writer_;
    AudioDecoder decoder_;
    DecoderGate gate_;
    TimeStretch stretch_;
    std::vector<int16_t> stretched_;
    double stretchSpeed_ = 0.0;
    int64_t loggedIn_ = 0;
    int64_t loggedOut_ = 0;
    int switchedStream_ = -1;
    std::optional<uint64_t> writtenGeneration_;
    double writtenEndSeconds_ = PlaybackEnd::kNoSamples;
};

}
