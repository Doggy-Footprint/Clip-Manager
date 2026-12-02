#include "DecodeTimestamps.h"

#include <cassert>
#include <cstdint>
#include <cstdio>
#include <optional>
#include <vector>

using clip::DecodeTimestamps;

namespace {

constexpr int64_t kFrame = 33'333;

struct Packet {
    std::optional<int64_t> pts;
    std::optional<int64_t> dts;
};

std::vector<int64_t> feed(DecodeTimestamps &timestamps, const std::vector<Packet> &packets) {
    std::vector<int64_t> codecInputs;
    for (const Packet &packet : packets) codecInputs.push_back(timestamps.input(packet.pts, packet.dts));
    return codecInputs;
}

std::vector<int64_t> present(DecodeTimestamps &timestamps, const std::vector<int64_t> &codecInputs,
                             const std::vector<int> &displayOrder) {
    std::vector<int64_t> shown;
    for (int decodeIndex : displayOrder) shown.push_back(timestamps.output(codecInputs[decodeIndex]));
    return shown;
}

std::vector<int64_t> frames(std::vector<int64_t> indices) {
    for (int64_t &index : indices) index *= kFrame;
    return indices;
}

void test_PL6_normal_h264AviWithoutPtsPlaysInDisplayOrderFromItsDts() {
    DecodeTimestamps timestamps;
    std::vector<int64_t> inputs =
            feed(timestamps, {{std::nullopt, 0}, {std::nullopt, kFrame}, {std::nullopt, 2 * kFrame}, {std::nullopt, 3 * kFrame}});

    std::vector<int64_t> shown = present(timestamps, inputs, {0, 2, 3, 1});

    assert(shown == frames({0, 1, 2, 3}));
}

void test_PL6_normal_xvidWithPtsOnlyOnBFramesPlaysInDisplayOrder() {
    DecodeTimestamps timestamps;
    std::vector<int64_t> inputs = feed(timestamps, {{std::nullopt, 0},
                                                    {std::nullopt, kFrame},
                                                    {2 * kFrame, 2 * kFrame},
                                                    {3 * kFrame, 3 * kFrame},
                                                    {std::nullopt, 4 * kFrame},
                                                    {5 * kFrame, 5 * kFrame},
                                                    {6 * kFrame, 6 * kFrame}});

    std::vector<int64_t> shown = present(timestamps, inputs, {0, 2, 3, 1, 5, 6, 4});

    assert(shown == frames({0, 1, 2, 3, 4, 5, 6}));
}

void test_PL6_normal_streamWithPtsKeepsTheCodecTimestamps() {
    DecodeTimestamps timestamps;
    std::vector<int64_t> inputs = feed(timestamps, {{0, -kFrame}, {3 * kFrame, 0}, {kFrame, kFrame}, {2 * kFrame, 2 * kFrame}});

    std::vector<int64_t> shown = present(timestamps, inputs, {0, 2, 3, 1});

    assert(inputs == frames({0, 3, 1, 2}));
    assert(shown == frames({0, 1, 2, 3}));
}

void test_PL6_edge_flushForgetsThePacketsOfTheOldPosition() {
    DecodeTimestamps timestamps;
    feed(timestamps, {{std::nullopt, 0}, {std::nullopt, kFrame}, {std::nullopt, 2 * kFrame}});
    timestamps.flush();
    std::vector<int64_t> inputs = feed(timestamps, {{std::nullopt, 90 * kFrame}, {std::nullopt, 91 * kFrame}});

    std::vector<int64_t> shown = present(timestamps, inputs, {0, 1});

    assert(shown == frames({90, 91}));
}

void test_PL6_edge_packetThatNeverDecodesIsForgottenWithinASecond() {
    DecodeTimestamps timestamps;
    std::vector<Packet> packets;
    for (int64_t i = 0; i < 60; ++i) packets.push_back({std::nullopt, i * kFrame});
    std::vector<int64_t> inputs = feed(timestamps, packets);
    std::vector<int> decodedOnly;
    for (int i = 0; i < 60; ++i) {
        if (i != 1) decodedOnly.push_back(i);
    }

    std::vector<int64_t> shown = present(timestamps, inputs, decodedOnly);

    assert(shown.back() == 59 * kFrame);
    assert(shown[shown.size() - 10] == 50 * kFrame);
}

void test_PL6_boundary_packetWithoutPtsOrDtsKeepsTheLastTime() {
    DecodeTimestamps timestamps;
    std::vector<int64_t> inputs = feed(timestamps, {{std::nullopt, 40 * kFrame}, {std::nullopt, std::nullopt}});

    assert(inputs == frames({40, 40}));
}

}

int main() {
    test_PL6_normal_h264AviWithoutPtsPlaysInDisplayOrderFromItsDts();
    test_PL6_normal_xvidWithPtsOnlyOnBFramesPlaysInDisplayOrder();
    test_PL6_normal_streamWithPtsKeepsTheCodecTimestamps();
    test_PL6_edge_flushForgetsThePacketsOfTheOldPosition();
    test_PL6_edge_packetThatNeverDecodesIsForgottenWithinASecond();
    test_PL6_boundary_packetWithoutPtsOrDtsKeepsTheLastTime();

    std::printf("DecodeTimestamps tests: all passed\n");
    return 0;
}
