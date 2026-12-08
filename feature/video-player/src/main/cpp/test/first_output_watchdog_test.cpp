#include "FirstOutputWatchdog.h"

#include <cassert>
#include <chrono>
#include <cstdio>

using clip::FirstOutputWatchdog;
using std::chrono::milliseconds;

namespace {

const FirstOutputWatchdog::Time kStart{};

FirstOutputWatchdog::Time at(int ms) { return kStart + milliseconds(ms); }

void aDecoderThatWasNeverFedIsNotStalled() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.account(at(5000));
    assert(!watchdog.stalled());
}

void aDecoderStallsAfterASecondOfFeedingWithoutOutput() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.inputQueued(at(10));
    watchdog.account(at(1009));
    assert(!watchdog.stalled());
    watchdog.account(at(1010));
    assert(watchdog.stalled());
}

void timeBeforeTheFirstInputIsNotCounted() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.account(at(900));
    watchdog.inputQueued(at(900));
    watchdog.account(at(1500));
    assert(!watchdog.stalled());
    watchdog.account(at(1900));
    assert(watchdog.stalled());
}

void timeBetweenFeedsIsNotCounted() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.inputQueued(at(0));
    watchdog.account(at(600));
    watchdog.beginFeed(at(5000));
    watchdog.account(at(5300));
    assert(!watchdog.stalled());
    watchdog.account(at(5400));
    assert(watchdog.stalled());
}

void laterInputsDoNotRestartTheCount() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.inputQueued(at(0));
    watchdog.account(at(700));
    watchdog.inputQueued(at(700));
    watchdog.account(at(1000));
    assert(watchdog.stalled());
}

void anyOutputClearsTheDecoderForGood() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.inputQueued(at(0));
    watchdog.account(at(500));
    watchdog.outputSeen();
    watchdog.account(at(5000));
    assert(watchdog.hasOutput());
    assert(!watchdog.stalled());
}

void aResetForgetsTheWaitAndTheOutput() {
    FirstOutputWatchdog watchdog;
    watchdog.beginFeed(at(0));
    watchdog.inputQueued(at(0));
    watchdog.account(at(1200));
    assert(watchdog.stalled());
    watchdog.reset();
    assert(!watchdog.stalled());
    assert(!watchdog.hasOutput());
    watchdog.beginFeed(at(2000));
    watchdog.inputQueued(at(2000));
    watchdog.account(at(2500));
    assert(!watchdog.stalled());
}

}

int main() {
    aDecoderThatWasNeverFedIsNotStalled();
    aDecoderStallsAfterASecondOfFeedingWithoutOutput();
    timeBeforeTheFirstInputIsNotCounted();
    timeBetweenFeedsIsNotCounted();
    laterInputsDoNotRestartTheCount();
    anyOutputClearsTheDecoderForGood();
    aResetForgetsTheWaitAndTheOutput();
    std::puts("FirstOutputWatchdog tests: all passed");
    return 0;
}
