#include "TimeStretch.h"

#include <algorithm>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <vector>

using clip::TimeStretch;

namespace {

constexpr int kRate = 48000;
constexpr int kChannels = 2;
constexpr double kPi = 3.14159265358979323846;
constexpr int kChunkFrames = 1024;

std::vector<int16_t> stereoSines(double leftHz, double rightHz, double seconds) {
    int frames = static_cast<int>(seconds * kRate);
    std::vector<int16_t> samples(static_cast<size_t>(frames) * kChannels);
    for (int i = 0; i < frames; ++i) {
        samples[2 * i] = static_cast<int16_t>(12000 * std::sin(2 * kPi * leftHz * i / kRate));
        samples[2 * i + 1] = static_cast<int16_t>(12000 * std::sin(2 * kPi * rightHz * i / kRate));
    }
    return samples;
}

int frameCount(const std::vector<int16_t> &samples) { return static_cast<int>(samples.size()) / kChannels; }

void feed(TimeStretch &stretch, const std::vector<int16_t> &input, std::vector<int16_t> *output) {
    for (int start = 0; start < frameCount(input); start += kChunkFrames) {
        int frames = std::min(kChunkFrames, frameCount(input) - start);
        stretch.process(input.data() + static_cast<size_t>(start) * kChannels, frames, output);
    }
}

std::vector<int16_t> stretched(const std::vector<int16_t> &input, double speed) {
    TimeStretch stretch(kRate, kChannels);
    stretch.setSpeed(speed);
    std::vector<int16_t> output;
    feed(stretch, input, &output);
    return output;
}

double zeroCrossingHz(const std::vector<int16_t> &samples, int channel) {
    int frames = frameCount(samples);
    int from = kRate / 10;
    int to = frames - kRate / 10;
    int crossings = 0;
    for (int i = from + 1; i < to; ++i) {
        bool before = samples[2 * (i - 1) + channel] >= 0;
        bool now = samples[2 * i + channel] >= 0;
        if (before != now) ++crossings;
    }
    return crossings / 2.0 / (static_cast<double>(to - from) / kRate);
}

void test_P8_normal_outputLastsInputOverSpeed() {
    std::vector<int16_t> input = stereoSines(440, 660, 4.0);
    for (double speed : {0.5, 1.5, 2.0, 0.25, 1.0}) {
        double expected = frameCount(input) / speed;
        double actual = frameCount(stretched(input, speed));
        std::printf("  speed %.2f: %d in, %.0f out, expected %.0f\n", speed, frameCount(input), actual, expected);
        assert(std::fabs(actual - expected) < 0.02 * expected);
    }
}

void test_P8_normal_bufferedMediaAccountsForEveryInputFrame() {
    std::vector<int16_t> input = stereoSines(440, 660, 2.0);
    for (double speed : {0.5, 1.5, 2.0}) {
        TimeStretch stretch(kRate, kChannels);
        stretch.setSpeed(speed);
        std::vector<int16_t> output;
        feed(stretch, input, &output);
        double consumedFrames = frameCount(input) - stretch.bufferedSeconds() * kRate;
        assert(std::fabs(frameCount(output) * speed - consumedFrames) <= 1.0);
    }
}

void test_P8_normal_stretchKeepsThePitchOfEachChannel() {
    std::vector<int16_t> input = stereoSines(440, 660, 3.0);
    for (double speed : {0.5, 1.5, 2.0}) {
        std::vector<int16_t> output = stretched(input, speed);
        double left = zeroCrossingHz(output, 0);
        double right = zeroCrossingHz(output, 1);
        std::printf("  speed %.2f: left %.1f Hz, right %.1f Hz\n", speed, left, right);
        assert(std::fabs(left - 440) < 440 * 0.02);
        assert(std::fabs(right - 660) < 660 * 0.02);
    }
}

void test_P8_normal_normalSpeedLeavesSamplesUntouched() {
    std::vector<int16_t> input = stereoSines(440, 660, 1.0);
    std::vector<int16_t> output = stretched(input, 1.0);
    int settled = kRate / 20;
    assert(frameCount(output) > kRate * 9 / 10);
    for (int i = settled * kChannels; i < static_cast<int>(output.size()); ++i) {
        assert(std::abs(output[i] - input[i]) <= 1);
    }
}

void test_P8_edge_speedChangeMidStreamAddsUpBothSegments() {
    std::vector<int16_t> first = stereoSines(440, 660, 1.0);
    std::vector<int16_t> second = stereoSines(440, 660, 1.0);
    TimeStretch stretch(kRate, kChannels);
    std::vector<int16_t> output;

    stretch.setSpeed(2.0);
    feed(stretch, first, &output);
    double consumedAtDouble = frameCount(first) - stretch.bufferedSeconds() * kRate;
    stretch.setSpeed(0.5);
    feed(stretch, second, &output);
    double consumedAtHalf = frameCount(first) + frameCount(second) - stretch.bufferedSeconds() * kRate - consumedAtDouble;

    assert(std::fabs(frameCount(output) - (consumedAtDouble / 2.0 + consumedAtHalf / 0.5)) <= 2.0);
    assert(std::fabs(frameCount(output) - kRate * (1.0 / 2.0 + 1.0 / 0.5)) < 0.1 * kRate);
}

void test_P8_edge_resetDropsAudioBufferedBeforeASeek() {
    TimeStretch stretch(kRate, kChannels);
    stretch.setSpeed(2.0);
    std::vector<int16_t> discarded;
    feed(stretch, stereoSines(440, 440, 0.5), &discarded);
    assert(stretch.bufferedSeconds() > 0.0);

    stretch.reset();
    assert(stretch.bufferedSeconds() == 0.0);

    std::vector<int16_t> output;
    feed(stretch, stereoSines(880, 880, 2.0), &output);
    assert(std::fabs(zeroCrossingHz(output, 0) - 880) < 880 * 0.02);
}

void test_P8_boundary_tooLittleInputHoldsOutputBack() {
    TimeStretch stretch(kRate, kChannels);
    stretch.setSpeed(2.0);
    std::vector<int16_t> input = stereoSines(440, 660, 0.002);
    std::vector<int16_t> output;

    stretch.process(input.data(), frameCount(input), &output);

    assert(output.empty());
    assert(std::fabs(stretch.bufferedSeconds() - frameCount(input) / static_cast<double>(kRate)) < 1e-9);
}

}

int main() {
    test_P8_normal_outputLastsInputOverSpeed();
    test_P8_normal_bufferedMediaAccountsForEveryInputFrame();
    test_P8_normal_stretchKeepsThePitchOfEachChannel();
    test_P8_normal_normalSpeedLeavesSamplesUntouched();
    test_P8_edge_speedChangeMidStreamAddsUpBothSegments();
    test_P8_edge_resetDropsAudioBufferedBeforeASeek();
    test_P8_boundary_tooLittleInputHoldsOutputBack();

    std::printf("TimeStretch tests: all passed\n");
    return 0;
}
