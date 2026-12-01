#pragma once

#include <cstdint>
#include <optional>

namespace clip {

enum class PacketAdmission { Drop, Feed, FlushThenFeed };

class DecoderGate {
public:
    PacketAdmission admit(uint64_t generation, bool keyframe) {
        if (fedGeneration_ == generation) return PacketAdmission::Feed;
        if (!keyframe) return PacketAdmission::Drop;
        fedGeneration_ = generation;
        return PacketAdmission::Feed;
    }

private:
    std::optional<uint64_t> fedGeneration_;
};

}
