#pragma once

#include <algorithm>
#include <cstdint>
#include <optional>

namespace clip {

enum class SinkStatus { Written, Disconnected, Unavailable };

struct SinkWrite {
    SinkStatus status;
    int frames;
};

enum class WriterGate { Write, Wait, Abandon };

template <typename Sink>
class AudioWriter {
public:
    static constexpr double kWaitSeconds = 0.01;
    static constexpr double kSilentSliceSeconds = 0.02;

    AudioWriter(Sink &sink, int sampleRate, int channels) : sink_(sink), sampleRate_(sampleRate), channels_(channels) {}

    template <typename Host>
    void write(Host &host, const int16_t *data, int frames, double mediaStart, double speed) {
        int done = 0;
        while (done < frames) {
            WriterGate gate = host.gate();
            if (gate == WriterGate::Abandon) return;
            if (gate == WriterGate::Wait) {
                host.sleepSeconds(kWaitSeconds);
                continue;
            }
            std::optional<int64_t> held = sink_.queuedFrames();
            host.setClock(mediaStart + (done - held.value_or(0)) * speed / sampleRate_);
            SinkWrite result = sink_.write(data + static_cast<int64_t>(done) * channels_, frames - done);
            if (result.status == SinkStatus::Written) {
                done += result.frames;
                if (result.frames > 0) reopenedWithoutPlaying_ = false;
            } else if (result.status == SinkStatus::Disconnected && !reopenedWithoutPlaying_) {
                reopenedWithoutPlaying_ = true;
                sink_.reopen();
            } else {
                done += playSilently(host, frames - done);
            }
        }
    }

private:
    template <typename Host>
    int playSilently(Host &host, int remaining) {
        int slice = std::min(remaining, static_cast<int>(sampleRate_ * kSilentSliceSeconds));
        host.sleepSeconds(static_cast<double>(slice) / sampleRate_);
        silentFrames_ += slice;
        if (silentFrames_ >= sampleRate_) {
            silentFrames_ = 0;
            reopenedWithoutPlaying_ = true;
            sink_.reopen();
        }
        return slice;
    }

    Sink &sink_;
    int sampleRate_;
    int channels_;
    int silentFrames_ = 0;
    bool reopenedWithoutPlaying_ = false;
};

}
