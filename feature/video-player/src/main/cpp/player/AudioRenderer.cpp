#include "AudioRenderer.h"

#include <chrono>
#include <thread>

#include "PlayerLog.h"

namespace clip {

namespace {

constexpr int kChannels = 2;
constexpr int kStretchLogSeconds = 5;
constexpr std::chrono::milliseconds kLandingGatePoll{10};

struct WriterHost {
    Playback &playback;
    uint64_t generation;

    WriterGate gate() const {
        if (!playback.running || playback.seeks.isStale(generation)) return WriterGate::Abandon;
        if (!playback.playing || playback.seeks.landingInProgress(generation)) return WriterGate::Wait;
        return WriterGate::Write;
    }

    void setClock(double mediaSeconds) { playback.clock.set(mediaSeconds); }

    void sleepSeconds(double seconds) const { std::this_thread::sleep_for(std::chrono::duration<double>(seconds)); }

    void awaitGate() const {
        auto opened = [this] { return gate() != WriterGate::Wait; };
        if (playback.playing) {
            playback.wake.waitFor(kLandingGatePoll, opened);
        } else {
            playback.wake.wait([&] { return opened() || playback.playing; });
        }
    }
};

}

AudioRenderer::AudioRenderer(Playback &playback, AudioOutput &output, AudioTrackSelector &track, JavaVM *vm,
                             const AVFormatContext *fmt, int sampleRate)
    : playback_(playback),
      output_(output),
      track_(track),
      vm_(vm),
      fmt_(fmt),
      sampleRate_(sampleRate),
      writer_(output, sampleRate, kChannels),
      decoder_(sampleRate, kChannels),
      stretch_(sampleRate, kChannels) {}

void AudioRenderer::run() {
    JNIEnv *env = nullptr;
    bool attached = vm_->AttachCurrentThread(&env, nullptr) == JNI_OK;
    output_.open(vm_, sampleRate_, kChannels);
    while (playback_.running) {
        if (!playback_.playing) {
            playback_.wake.wait([this] { return !playback_.running || playback_.playing; });
            continue;
        }
        std::optional<TaggedPacket> next = playback_.audioQueue.tryPop();
        if (!next) {
            playback_.wake.wait([this] { return !playback_.running || !playback_.audioQueue.empty(); });
            continue;
        }
        process(*next);
    }
    if (attached) vm_->DetachCurrentThread();
}

void AudioRenderer::process(TaggedPacket tagged) {
    AVPacket *packet = tagged.packet;
    if (playback_.seeks.isStale(tagged.generation)) {
        av_packet_free(&packet);
        return;
    }
    bool endOfStream = packet == nullptr;
    AudioAdmission admission = endOfStream ? AudioAdmission::Decode : track_.admit(packet->stream_index);
    if (admission == AudioAdmission::Drop) {
        av_packet_free(&packet);
        return;
    }
    if (admission == AudioAdmission::OpenThenDecode) openTrack(packet->stream_index);
    if (gate_.admitIndependent(tagged.generation) == PacketAdmission::FlushThenFeed) {
        decoder_.flush();
        stretch_.reset();
    }
    decoder_.decode(packet, [&](const int16_t *pcm, int frames, double pts) {
        play(pcm, frames, pts, tagged.generation);
    });
    av_packet_free(&packet);
    if (endOfStream && !playback_.seeks.isStale(tagged.generation)) {
        playback_.end->audioEnded(tagged.generation, writtenGeneration_ == tagged.generation
                                                             ? writtenEndSeconds_
                                                             : PlaybackEnd::kNoSamples);
    }
}

void AudioRenderer::openTrack(int streamIndex) {
    bool opened = decoder_.open(fmt_->streams[streamIndex]);
    gate_ = DecoderGate{};
    stretch_.reset();
    switchedStream_ = streamIndex;
    LOGI("audio track decoder open stream=%d ok=%d clock_ms=%lld speed=%.2f", streamIndex, opened ? 1 : 0,
         static_cast<long long>(playback_.clock.get() * 1000), playback_.clock.rate());
}

void AudioRenderer::play(const int16_t *pcm, int frames, double ptsSeconds, uint64_t generation) {
    if (playback_.seeks.isStale(generation)) return;
    double speed = playback_.clock.rate();
    if (speed != stretchSpeed_) {
        stretch_.setSpeed(speed);
        stretchSpeed_ = speed;
        loggedIn_ = 0;
        loggedOut_ = 0;
    }
    double mediaStart = playback_.timeline.positionSeconds(ptsSeconds) - stretch_.bufferedSeconds();
    stretched_.clear();
    stretch_.process(pcm, frames, &stretched_);
    int outFrames = static_cast<int>(stretched_.size() / kChannels);
    if (outFrames > 0) write(outFrames, mediaStart, speed, generation);
    logStretch(speed, frames, outFrames);
}

void AudioRenderer::write(int frames, double mediaStart, double speed, uint64_t generation) {
    if (switchedStream_ >= 0) {
        LOGI("audio track first write stream=%d pts_ms=%lld clock_ms=%lld", switchedStream_,
             static_cast<long long>(mediaStart * 1000), static_cast<long long>(playback_.clock.get() * 1000));
        switchedStream_ = -1;
    }
    WriterHost host{playback_, generation};
    writer_.write(host, stretched_.data(), frames, mediaStart, speed);
    if (!playback_.seeks.isStale(generation)) {
        writtenGeneration_ = generation;
        writtenEndSeconds_ = mediaStart + frames * speed / sampleRate_;
    }
}

void AudioRenderer::logStretch(double speed, int inFrames, int outFrames) {
    loggedIn_ += inFrames;
    loggedOut_ += outFrames;
    if (loggedIn_ < kStretchLogSeconds * sampleRate_) return;
    LOGI("audio stretch speed=%.2f in_frames=%lld out_frames=%lld out_per_in=%.3f", speed,
         static_cast<long long>(loggedIn_), static_cast<long long>(loggedOut_),
         static_cast<double>(loggedOut_) / loggedIn_);
    loggedIn_ = 0;
    loggedOut_ = 0;
}

}
