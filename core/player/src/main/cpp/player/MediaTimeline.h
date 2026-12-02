#pragma once

#include <cstdint>

namespace clip {

class MediaTimeline {
public:
    explicit MediaTimeline(int64_t originMicros = 0) : originMicros_(originMicros) {}

    double positionSeconds(double streamSeconds) const { return streamSeconds - originMicros_ / 1e6; }

    int64_t streamMicros(int64_t positionMs) const { return originMicros_ + positionMs * 1000; }

    int64_t streamMs(int64_t positionMs) const { return streamMicros(positionMs) / 1000; }

private:
    int64_t originMicros_;
};

}
