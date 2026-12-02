#pragma once

#include <cstdint>
#include <optional>

namespace clip {

class DecodeTimestamps {
public:
    int64_t input(std::optional<int64_t> ptsMicros, std::optional<int64_t> dtsMicros) {
        return ptsMicros ? *ptsMicros : 0;
    }

    int64_t output(int64_t codecMicros) { return codecMicros; }

    void flush() {}
};

}
