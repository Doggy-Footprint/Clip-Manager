#include "PacketQueue.h"
#include "Wakeup.h"

#include <atomic>
#include <cassert>
#include <chrono>
#include <cstdio>
#include <functional>
#include <future>
#include <optional>
#include <thread>

using clip::PacketQueue;
using clip::TaggedPacket;
using clip::Wakeup;

namespace {

constexpr auto kPrompt = std::chrono::seconds(2);

template <typename Ready>
void assertWakes(Wakeup &wakeup, Ready ready, const std::function<void()> &change) {
    std::atomic<bool> waiting{false};
    auto waiter = std::async(std::launch::async, [&] {
        waiting = true;
        wakeup.wait(ready);
    });
    while (!waiting) std::this_thread::yield();
    std::this_thread::sleep_for(std::chrono::milliseconds(50));
    change();
    assert(waiter.wait_for(kPrompt) == std::future_status::ready);
}

void aConsumerWaitingForAPacketWakesWhenOneArrives() {
    Wakeup wakeup;
    PacketQueue queue(wakeup);
    assertWakes(wakeup, [&] { return !queue.empty(); }, [&] { queue.push(av_packet_alloc(), 1); });
    std::optional<TaggedPacket> popped = queue.tryPop();
    assert(popped.has_value() && popped->generation == 1);
    av_packet_free(&popped->packet);
}

void aConsumerWaitingForAPacketWakesWhenTheStateItWatchesChanges() {
    Wakeup wakeup;
    PacketQueue queue(wakeup);
    std::atomic<bool> surfaceChanged{false};
    assertWakes(wakeup, [&] { return surfaceChanged || !queue.empty(); }, [&] {
        surfaceChanged = true;
        wakeup.notify();
    });
    assert(!queue.tryPop().has_value());
}

void aProducerWaitingForRoomWakesWhenAPacketIsTaken() {
    Wakeup wakeup;
    PacketQueue queue(wakeup);
    for (int i = 0; i < 4; ++i) queue.push(av_packet_alloc(), 1);
    assertWakes(wakeup, [&] { return queue.size() < 4; }, [&] {
        std::optional<TaggedPacket> popped = queue.tryPop();
        av_packet_free(&popped->packet);
    });
}

void aProducerWaitingForRoomWakesWhenTheQueueIsFlushed() {
    Wakeup wakeup;
    PacketQueue queue(wakeup);
    for (int i = 0; i < 4; ++i) queue.push(av_packet_alloc(), 1);
    assertWakes(wakeup, [&] { return queue.empty(); }, [&] { queue.flush(); });
}

void anIdleWaiterIsNotWokenWhileNothingChanges() {
    Wakeup wakeup;
    std::atomic<int> checks{0};
    std::atomic<bool> stop{false};
    auto waiter = std::async(std::launch::async, [&] {
        wakeup.wait([&] {
            ++checks;
            return stop.load();
        });
    });
    std::this_thread::sleep_for(std::chrono::milliseconds(300));
    int idleChecks = checks;
    stop = true;
    wakeup.notify();
    assert(waiter.wait_for(kPrompt) == std::future_status::ready);
    assert(idleChecks <= 2);
}

void aTimedWaitEndsAtItsDeadlineWithoutAChange() {
    Wakeup wakeup;
    auto start = std::chrono::steady_clock::now();
    bool ready = wakeup.waitFor(std::chrono::milliseconds(30), [] { return false; });
    auto waited = std::chrono::steady_clock::now() - start;
    assert(!ready);
    assert(waited >= std::chrono::milliseconds(30) && waited < kPrompt);
}

}

int main() {
    aConsumerWaitingForAPacketWakesWhenOneArrives();
    aConsumerWaitingForAPacketWakesWhenTheStateItWatchesChanges();
    aProducerWaitingForRoomWakesWhenAPacketIsTaken();
    aProducerWaitingForRoomWakesWhenTheQueueIsFlushed();
    anIdleWaiterIsNotWokenWhileNothingChanges();
    aTimedWaitEndsAtItsDeadlineWithoutAChange();
    std::puts("PacketQueue tests: all passed");
    return 0;
}
