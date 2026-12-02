#pragma once

#include <cstdint>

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
    AudioWriter(Sink &sink, int sampleRate, int channels) : sink_(sink), sampleRate_(sampleRate), channels_(channels) {}

    template <typename Host>
    void write(Host &host, const int16_t *data, int frames, double mediaStart, double speed) {
        if (host.gate() != WriterGate::Write) return;
        host.setClock(mediaStart);
        sink_.write(data, frames);
    }

private:
    Sink &sink_;
    int sampleRate_;
    int channels_;
};

}
