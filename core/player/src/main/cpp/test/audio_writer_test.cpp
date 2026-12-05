#include "AudioWriter.h"

#include <algorithm>
#include <cassert>
#include <climits>
#include <cmath>
#include <cstdio>
#include <deque>
#include <optional>
#include <vector>

using clip::AudioWriter;
using clip::SinkStatus;
using clip::SinkWrite;
using clip::WriterGate;

namespace {

constexpr int kRate = 48000;
constexpr int kChannels = 2;

struct FakeSink {
    bool hasStream = true;
    bool disconnected = false;
    int maxFramesPerWrite = INT_MAX;
    int writesBeforeDisconnect = -1;
    int writesBeforeDisconnectAfterReopen = -1;
    std::deque<bool> reopenResults;
    std::optional<int64_t> queued;
    int reopens = 0;
    std::vector<int16_t> played;

    std::optional<int64_t> queuedFrames() const { return queued; }

    SinkWrite write(const int16_t *data, int frames) {
        if (!hasStream) return {SinkStatus::Unavailable, 0};
        if (writesBeforeDisconnect == 0) disconnected = true;
        if (disconnected) return {SinkStatus::Disconnected, 0};
        if (writesBeforeDisconnect > 0) --writesBeforeDisconnect;
        int accepted = std::min(frames, maxFramesPerWrite);
        played.insert(played.end(), data, data + accepted * kChannels);
        return {SinkStatus::Written, accepted};
    }

    bool reopen() {
        ++reopens;
        bool opened = true;
        if (!reopenResults.empty()) {
            opened = reopenResults.front();
            reopenResults.pop_front();
        }
        hasStream = opened;
        disconnected = false;
        writesBeforeDisconnect = writesBeforeDisconnectAfterReopen;
        return opened;
    }
};

struct FakeHost {
    std::deque<WriterGate> script;
    std::vector<double> clock;
    double slept = 0.0;
    int gateWaits = 0;

    WriterGate gate() {
        if (script.empty()) return WriterGate::Write;
        WriterGate next = script.front();
        script.pop_front();
        return next;
    }

    void setClock(double mediaSeconds) { clock.push_back(mediaSeconds); }

    void sleepSeconds(double seconds) { slept += seconds; }

    void awaitGate() { ++gateWaits; }
};

std::vector<int16_t> pcm(int frames) {
    std::vector<int16_t> samples(static_cast<size_t>(frames) * kChannels);
    for (size_t i = 0; i < samples.size(); ++i) samples[i] = static_cast<int16_t>(i % 30000);
    return samples;
}

std::vector<int16_t> tail(const std::vector<int16_t> &samples, int frames) {
    return {samples.end() - static_cast<long>(frames) * kChannels, samples.end()};
}

bool near(double actual, double expected) { return std::fabs(actual - expected) < 1e-9; }

void write(FakeSink &sink, FakeHost &host, const std::vector<int16_t> &samples, double mediaStart, double speed) {
    AudioWriter<FakeSink> writer(sink, kRate, kChannels);
    writer.write(host, samples.data(), static_cast<int>(samples.size() / kChannels), mediaStart, speed);
}

void test_PL7_normal_writeCutShortByTheTimeoutStillPlaysTheTail() {
    FakeSink sink;
    sink.maxFramesPerWrite = 100;
    FakeHost host;
    std::vector<int16_t> chunk = pcm(1000);

    write(sink, host, chunk, 10.0, 1.0);

    assert(sink.played == chunk);
}

void test_PL7_normal_clockFollowsTheFirstFrameOfEachPartialWrite() {
    FakeSink sink;
    sink.maxFramesPerWrite = 480;
    FakeHost host;

    write(sink, host, pcm(1440), 10.0, 0.5);

    assert(host.clock.size() == 3);
    assert(near(host.clock[0], 10.0));
    assert(near(host.clock[1], 10.005));
    assert(near(host.clock[2], 10.010));
}

void test_PL1_normal_outputChangeReopensTheStreamAndPlaysTheRestOfTheChunk() {
    FakeSink sink;
    sink.maxFramesPerWrite = 300;
    sink.writesBeforeDisconnect = 1;
    FakeHost host;
    std::vector<int16_t> chunk = pcm(1000);

    write(sink, host, chunk, 10.0, 1.0);

    assert(sink.reopens == 1);
    assert(sink.played == chunk);
}

void test_PL1_normal_streamThatDisconnectedWhilePausedIsReopenedOnTheNextChunk() {
    FakeSink sink;
    sink.disconnected = true;
    FakeHost host;
    std::vector<int16_t> chunk = pcm(1000);

    write(sink, host, chunk, 10.0, 1.0);

    assert(sink.reopens == 1);
    assert(sink.played == chunk);
}

void test_PL1_normal_withoutAnOutputTheChunkStillTakesItsPlayingTime() {
    FakeSink sink;
    sink.hasStream = false;
    sink.reopenResults = {false, false, false};
    FakeHost host;

    write(sink, host, pcm(4800), 10.0, 2.0);

    assert(sink.played.empty());
    assert(std::fabs(host.slept - 0.1) < 1e-6);
    assert(!host.clock.empty());
    assert(std::is_sorted(host.clock.begin(), host.clock.end()));
    assert(host.clock.back() < 10.2);
}

void test_PL1_edge_outputThatComesBackIsReopenedAfterASecondWithoutIt() {
    FakeSink sink;
    sink.disconnected = true;
    sink.reopenResults = {false, true};
    FakeHost host;
    std::vector<int16_t> chunk = pcm(2 * kRate);

    write(sink, host, chunk, 10.0, 1.0);

    assert(sink.reopens == 2);
    assert(std::fabs(host.slept - 1.0) < 1e-6);
    assert(sink.played == tail(chunk, kRate));
}

void test_PL1_edge_streamThatDropsRightAfterEveryReopenIsPacedNotSpun() {
    FakeSink sink;
    sink.disconnected = true;
    sink.writesBeforeDisconnectAfterReopen = 0;
    FakeHost host;

    write(sink, host, pcm(kRate), 10.0, 1.0);

    assert(sink.reopens <= 2);
    assert(std::fabs(host.slept - 1.0) < 1e-6);
}

void test_PL7_normal_pausingInTheMiddleOfAChunkKeepsItsTailForResume() {
    FakeSink sink;
    sink.maxFramesPerWrite = 100;
    FakeHost host;
    host.script = {WriterGate::Write, WriterGate::Wait, WriterGate::Wait};
    std::vector<int16_t> chunk = pcm(1000);

    write(sink, host, chunk, 10.0, 1.0);

    assert(sink.played == chunk);
    assert(host.gateWaits == 2);
    assert(host.slept == 0.0);
}

void test_PL7_boundary_seekInTheMiddleOfAChunkDropsItsStaleTail() {
    FakeSink sink;
    sink.maxFramesPerWrite = 100;
    FakeHost host;
    host.script = {WriterGate::Write, WriterGate::Abandon};
    std::vector<int16_t> chunk = pcm(1000);

    write(sink, host, chunk, 10.0, 1.0);

    assert(sink.played == std::vector<int16_t>(chunk.begin(), chunk.begin() + 100 * kChannels));
}

void test_PL8_normal_clockTrailsTheWrittenAudioByWhatTheOutputStillHolds() {
    FakeSink sink;
    sink.queued = 9600;
    FakeHost host;

    write(sink, host, pcm(1000), 10.0, 1.0);

    assert(host.clock.size() == 1);
    assert(near(host.clock[0], 9.8));
}

void test_PL8_normal_heldAudioCountsAtThePlaybackSpeed() {
    FakeSink sink;
    sink.queued = 9600;
    FakeHost host;

    write(sink, host, pcm(1000), 10.0, 2.0);

    assert(near(host.clock[0], 9.6));
}

void test_PL8_boundary_outputWithoutTimestampsKeepsTheWrittenPosition() {
    FakeSink sink;
    FakeHost host;

    write(sink, host, pcm(1000), 10.0, 1.0);

    assert(near(host.clock[0], 10.0));
}

}

int main() {
    test_PL7_normal_writeCutShortByTheTimeoutStillPlaysTheTail();
    test_PL7_normal_clockFollowsTheFirstFrameOfEachPartialWrite();
    test_PL1_normal_outputChangeReopensTheStreamAndPlaysTheRestOfTheChunk();
    test_PL1_normal_streamThatDisconnectedWhilePausedIsReopenedOnTheNextChunk();
    test_PL1_normal_withoutAnOutputTheChunkStillTakesItsPlayingTime();
    test_PL1_edge_outputThatComesBackIsReopenedAfterASecondWithoutIt();
    test_PL1_edge_streamThatDropsRightAfterEveryReopenIsPacedNotSpun();
    test_PL7_normal_pausingInTheMiddleOfAChunkKeepsItsTailForResume();
    test_PL7_boundary_seekInTheMiddleOfAChunkDropsItsStaleTail();
    test_PL8_normal_clockTrailsTheWrittenAudioByWhatTheOutputStillHolds();
    test_PL8_normal_heldAudioCountsAtThePlaybackSpeed();
    test_PL8_boundary_outputWithoutTimestampsKeepsTheWrittenPosition();

    std::printf("AudioWriter tests: all passed\n");
    return 0;
}
