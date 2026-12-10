#include "DecoderGate.h"
#include "SeekController.h"

#include <atomic>
#include <cassert>
#include <chrono>
#include <cstdint>
#include <cstdio>
#include <optional>
#include <thread>
#include <vector>

using clip::DecoderGate;
using clip::PacketAdmission;
using clip::SeekController;
using clip::SeekMode;
using clip::SeekRequest;
using std::chrono::milliseconds;

namespace {

void test_C12_normal_singleRequestIsTakenExactlyOnce() {
    SeekController controller;

    uint64_t g = controller.request(1000, SeekMode::Scrub);
    assert(g == controller.generation());

    std::optional<SeekRequest> req = controller.take();
    assert(req.has_value());
    assert(req->positionMs == 1000);
    assert(req->mode == SeekMode::Scrub);
    assert(req->generation == g);

    assert(!controller.take().has_value());
}

void test_C13_normal_onlyLatestRequestSurvivesMerge() {
    SeekController controller;

    uint64_t g1 = controller.request(1000, SeekMode::Scrub);
    uint64_t g2 = controller.request(2000, SeekMode::Scrub);
    uint64_t g3 = controller.request(3000, SeekMode::Exact);
    assert(g1 < g2);
    assert(g2 < g3);

    std::optional<SeekRequest> req = controller.take();
    assert(req.has_value());
    assert(req->positionMs == 3000);
    assert(req->mode == SeekMode::Exact);
    assert(req->generation == g3);

    assert(!controller.take().has_value());
}

void test_C14_normal_isStaleReflectsWhetherGenerationIsLatest() {
    SeekController controller;

    uint64_t g1 = controller.request(1000, SeekMode::Scrub);
    uint64_t g2 = controller.request(2000, SeekMode::Scrub);

    assert(controller.isStale(g1));
    assert(!controller.isStale(g2));
}

void test_C15_boundary_freshControllerHasZeroGenerationAndNoRequest() {
    SeekController controller;

    assert(!controller.take().has_value());
    assert(controller.generation() == 0);
    assert(!controller.isStale(0));
}

void test_C16_edge_concurrentRequestsLeaveConsistentFinalState() {
    SeekController controller;
    const int kThreads = 8;
    const int kRequestsPerThread = 1000;

    std::atomic<bool> stopConsumer{false};
    std::thread consumer([&]() {
        while (!stopConsumer.load()) {
            controller.take();
        }
    });

    std::vector<std::thread> producers;
    producers.reserve(kThreads);
    for (int t = 0; t < kThreads; ++t) {
        producers.emplace_back([&controller, t, kRequestsPerThread]() {
            for (int i = 0; i < kRequestsPerThread; ++i) {
                controller.request(static_cast<int64_t>(t * kRequestsPerThread + i), SeekMode::Scrub);
            }
        });
    }
    for (auto& th : producers) {
        th.join();
    }

    stopConsumer.store(true);
    consumer.join();

    const uint64_t expectedGeneration = static_cast<uint64_t>(kThreads * kRequestsPerThread);
    assert(controller.generation() == expectedGeneration);

    std::optional<SeekRequest> last = controller.take();
    if (last.has_value()) {
        assert(last->generation == expectedGeneration);
    }
}

void test_C17_normal_restoreBeforeTargetFrameRenderedKeepsTarget() {
    SeekController controller;

    controller.request(11366, SeekMode::Exact);
    controller.take();

    controller.requestRestore(0);
    std::optional<SeekRequest> afterSurfaceAttach = controller.take();
    assert(afterSurfaceAttach.has_value());
    assert(afterSurfaceAttach->positionMs == 11366);

    controller.requestRestore(0);
    std::optional<SeekRequest> afterSoftwareFallback = controller.take();
    assert(afterSoftwareFallback.has_value());
    assert(afterSoftwareFallback->positionMs == 11366);
}

void test_C18_normal_restoreAfterRestoredFrameRenderedUsesRenderedPosition() {
    SeekController controller;

    controller.request(11366, SeekMode::Exact);
    controller.take();
    uint64_t restored = controller.requestRestore(0);
    controller.take();
    controller.markRendered(restored);

    controller.requestRestore(12000);
    std::optional<SeekRequest> req = controller.take();
    assert(req.has_value());
    assert(req->positionMs == 12000);
}

void test_C19_edge_staleRenderDoesNotSettleNewerTarget() {
    SeekController controller;

    uint64_t g1 = controller.request(1000, SeekMode::Scrub);
    controller.take();
    controller.request(2000, SeekMode::Scrub);
    controller.markRendered(g1);

    controller.requestRestore(1000);
    std::optional<SeekRequest> req = controller.take();
    assert(req.has_value());
    assert(req->positionMs == 2000);
    assert(req->mode == SeekMode::Scrub);
}

void test_C20_boundary_restoreWithoutAnyRequestUsesRenderedPosition() {
    SeekController controller;

    controller.requestRestore(0);
    std::optional<SeekRequest> req = controller.take();
    assert(req.has_value());
    assert(req->positionMs == 0);
    assert(req->mode == SeekMode::Exact);
}

void aRequestIsPendingUntilTheDemuxerTakesIt() {
    SeekController controller;
    assert(!controller.hasPending());
    controller.request(1000, SeekMode::Exact);
    assert(controller.hasPending());
    controller.take();
    assert(!controller.hasPending());
    controller.requestRestore(1000);
    assert(controller.hasPending());
}

void restoreOfADrawnFrameSeeksExactlyBackToIt() {
    SeekController controller;
    uint64_t generation = controller.request(8'000, SeekMode::Exact);
    controller.take();
    controller.markRendered(generation);

    controller.requestRestore(8'033);
    std::optional<SeekRequest> req = controller.take();

    assert(req.has_value());
    assert(req->positionMs == 8'033);
    assert(req->mode == SeekMode::Exact);
}

void test_PL4_normal_seekNotYetOnScreenReportsItsTargetAsThePosition() {
    SeekController controller;

    controller.request(0, SeekMode::Exact);

    assert(controller.positionMs(59'967) == 0);
}

void test_PL4_normal_seekOnScreenReportsTheFrameItLandedOn() {
    SeekController controller;
    uint64_t generation = controller.request(65'000, SeekMode::Exact);

    controller.markRendered(generation);

    assert(controller.positionMs(60'000) == 60'000);
}

void test_PL4_edge_frameOfAnOlderSeekStillReportsTheNewestTarget() {
    SeekController controller;
    uint64_t first = controller.request(10'000, SeekMode::Exact);
    controller.request(20'000, SeekMode::Exact);

    controller.markRendered(first);

    assert(controller.positionMs(10'000) == 20'000);
}

void test_PL4_boundary_playerThatNeverSoughtReportsTheRenderedFrame() {
    SeekController controller;

    assert(controller.positionMs(1'234) == 1'234);
}

void test_PL4_normal_seekNotYetOnScreenIsStillSeeking() {
    SeekController controller;

    controller.request(60'000, SeekMode::Exact);

    assert(controller.isSeeking());
}

void test_PL4_normal_seekOnScreenIsNoLongerSeeking() {
    SeekController controller;
    uint64_t generation = controller.request(60'000, SeekMode::Exact);

    controller.markRendered(generation);

    assert(!controller.isSeeking());
}

void test_PL4_edge_frameOfAnOlderSeekLeavesTheNewestSeeking() {
    SeekController controller;
    uint64_t first = controller.request(50'000, SeekMode::Exact);
    controller.request(60'000, SeekMode::Exact);

    controller.markRendered(first);

    assert(controller.isSeeking());
}

void test_PL4_edge_restoreAfterANewSurfaceIsSeekingUntilItsFrameIsDrawn() {
    SeekController controller;
    controller.markRendered(controller.request(59'000, SeekMode::Exact));

    uint64_t restore = controller.requestRestore(59'500);
    assert(controller.isSeeking());

    controller.markRendered(restore);
    assert(!controller.isSeeking());
}

void test_PL4_boundary_playerThatNeverSoughtIsNotSeeking() {
    SeekController controller;

    assert(!controller.isSeeking());
}

void seekIsLandingUntilItsFrameIsDrawn() {
    SeekController controller;
    uint64_t generation = controller.request(60'000, SeekMode::Exact);

    assert(controller.landingInProgress(generation));

    controller.markRendered(generation);
    assert(!controller.landingInProgress(generation));
}

void playerThatNeverSoughtHasNoLandingInProgress() {
    SeekController controller;

    assert(!controller.landingInProgress(controller.generation()));
}

void landingWithoutProgressForTheStallTimeoutIsNoLongerInProgress() {
    SeekController controller;
    SeekController::Time requested = SeekController::now();
    uint64_t generation = controller.request(60'000, SeekMode::Exact);
    SeekController::Time afterRequest = SeekController::now();

    assert(controller.landingInProgress(generation, requested + SeekController::kLandingStallTimeout - milliseconds(1)));
    assert(!controller.landingInProgress(generation, afterRequest + SeekController::kLandingStallTimeout));
}

void decodedFramesKeepASlowLandingInProgress() {
    SeekController controller;
    uint64_t generation = controller.request(60'000, SeekMode::Exact);
    SeekController::Time decoded = SeekController::now() + milliseconds(1500);

    controller.markLandingProgress(generation, decoded);

    assert(controller.landingInProgress(generation, decoded + SeekController::kLandingStallTimeout - milliseconds(1)));
    assert(!controller.landingInProgress(generation, decoded + SeekController::kLandingStallTimeout));
}

void progressOfAnOlderSeekDoesNotKeepTheNewestLandingInProgress() {
    SeekController controller;
    uint64_t older = controller.request(50'000, SeekMode::Exact);
    uint64_t newest = controller.request(60'000, SeekMode::Exact);
    SeekController::Time afterRequest = SeekController::now();

    controller.markLandingProgress(older, afterRequest + milliseconds(1500));

    assert(!controller.landingInProgress(newest, afterRequest + SeekController::kLandingStallTimeout));
}

void takenSeekReportsTheTimeSinceTheDemuxerTookIt() {
    SeekController controller;
    uint64_t generation = controller.request(60'000, SeekMode::Exact);
    SeekController::Time taken = SeekController::now();
    controller.take(taken);

    assert(controller.sinceTaken(generation, taken + milliseconds(250)) == milliseconds(250));
}

void olderSeekLandingAfterANewerTakeHasNoTimeSinceTaken() {
    SeekController controller;
    uint64_t older = controller.request(50'000, SeekMode::Exact);
    controller.take(SeekController::now());
    uint64_t newer = controller.request(60'000, SeekMode::Exact);
    SeekController::Time newerTaken = SeekController::now() + milliseconds(500);
    controller.take(newerTaken);

    assert(!controller.sinceTaken(older, newerTaken + milliseconds(100)).has_value());
    assert(controller.sinceTaken(newer, newerTaken + milliseconds(100)) == milliseconds(100));
}

void newerRequestNotYetTakenKeepsTheTakenSeeksTime() {
    SeekController controller;
    uint64_t taken = controller.request(50'000, SeekMode::Exact);
    SeekController::Time takenAt = SeekController::now();
    controller.take(takenAt);
    controller.request(60'000, SeekMode::Exact);

    assert(controller.sinceTaken(taken, takenAt + milliseconds(300)) == milliseconds(300));
}

void seekNotYetTakenHasNoTimeSinceTaken() {
    SeekController controller;
    uint64_t generation = controller.request(60'000, SeekMode::Exact);

    assert(!controller.sinceTaken(generation).has_value());
}

void playerThatNeverSoughtHasNoTimeSinceTaken() {
    SeekController controller;

    assert(!controller.sinceTaken(controller.generation()).has_value());
}

void takenSeekWantsALandingUntilItsFrameLands() {
    SeekController controller;
    uint64_t generation = controller.request(60'000, SeekMode::Exact);
    controller.take();

    assert(controller.landingPending());

    controller.markRendered(generation);
    assert(!controller.landingPending());
}

void landingOfAnOlderSeekAfterANewerTakeStillWantsTheNewerLanding() {
    SeekController controller;
    uint64_t older = controller.request(50'000, SeekMode::Scrub);
    controller.take();
    uint64_t newer = controller.request(60'000, SeekMode::Exact);
    controller.take();

    controller.markRendered(older);
    assert(controller.landingPending());

    controller.markRendered(newer);
    assert(!controller.landingPending());
}

void playerThatNeverSoughtWantsNoLanding() {
    SeekController controller;

    assert(!controller.landingPending());
}

void test_P15_normal_freshDecoderTakesFirstKeyframeWithoutFlush() {
    DecoderGate gate;

    assert(gate.admit(1, true) == PacketAdmission::Feed);
    assert(gate.admit(1, false) == PacketAdmission::Feed);
}

void test_P15_normal_laterSeekFlushesBeforeItsKeyframeAndNeverAfter() {
    DecoderGate gate;
    gate.admit(1, true);
    gate.admit(1, false);

    assert(gate.admit(2, true) == PacketAdmission::FlushThenFeed);
    assert(gate.admit(2, false) == PacketAdmission::Feed);
    assert(gate.admit(2, false) == PacketAdmission::Feed);
}

void test_P15_edge_newSeekDropsPacketsUntilItsKeyframe() {
    DecoderGate gate;
    gate.admit(1, true);

    assert(gate.admit(2, false) == PacketAdmission::Drop);
    assert(gate.admit(2, true) == PacketAdmission::FlushThenFeed);
    assert(gate.admit(2, false) == PacketAdmission::Feed);
}

void test_P15_boundary_freshDecoderDropsLeadingNonKeyframes() {
    DecoderGate gate;

    assert(gate.admit(1, false) == PacketAdmission::Drop);
    assert(gate.admit(1, true) == PacketAdmission::Feed);
}

void test_P16_normal_freshAudioDecoderTakesItsFirstPacketWithoutFlush() {
    DecoderGate gate;

    assert(gate.admitIndependent(0) == PacketAdmission::Feed);
    assert(gate.admitIndependent(0) == PacketAdmission::Feed);
}

void test_P16_normal_audioFlushesOnTheFirstPacketOfASeekAndNeverAfter() {
    DecoderGate gate;
    gate.admitIndependent(1);
    gate.admitIndependent(1);

    assert(gate.admitIndependent(2) == PacketAdmission::FlushThenFeed);
    assert(gate.admitIndependent(2) == PacketAdmission::Feed);
    assert(gate.admitIndependent(2) == PacketAdmission::Feed);
}

void test_P16_edge_everyBackToBackSeekFlushesOnce() {
    DecoderGate gate;
    gate.admitIndependent(1);

    assert(gate.admitIndependent(3) == PacketAdmission::FlushThenFeed);
    assert(gate.admitIndependent(4) == PacketAdmission::FlushThenFeed);
    assert(gate.admitIndependent(4) == PacketAdmission::Feed);
}

}

int main() {
    test_C12_normal_singleRequestIsTakenExactlyOnce();
    test_C13_normal_onlyLatestRequestSurvivesMerge();
    test_C14_normal_isStaleReflectsWhetherGenerationIsLatest();
    test_C15_boundary_freshControllerHasZeroGenerationAndNoRequest();
    test_C16_edge_concurrentRequestsLeaveConsistentFinalState();
    test_C17_normal_restoreBeforeTargetFrameRenderedKeepsTarget();
    test_C18_normal_restoreAfterRestoredFrameRenderedUsesRenderedPosition();
    test_C19_edge_staleRenderDoesNotSettleNewerTarget();
    test_C20_boundary_restoreWithoutAnyRequestUsesRenderedPosition();
    aRequestIsPendingUntilTheDemuxerTakesIt();
    restoreOfADrawnFrameSeeksExactlyBackToIt();
    test_PL4_normal_seekNotYetOnScreenReportsItsTargetAsThePosition();
    test_PL4_normal_seekOnScreenReportsTheFrameItLandedOn();
    test_PL4_edge_frameOfAnOlderSeekStillReportsTheNewestTarget();
    test_PL4_boundary_playerThatNeverSoughtReportsTheRenderedFrame();
    test_PL4_normal_seekNotYetOnScreenIsStillSeeking();
    test_PL4_normal_seekOnScreenIsNoLongerSeeking();
    test_PL4_edge_frameOfAnOlderSeekLeavesTheNewestSeeking();
    test_PL4_edge_restoreAfterANewSurfaceIsSeekingUntilItsFrameIsDrawn();
    test_PL4_boundary_playerThatNeverSoughtIsNotSeeking();
    seekIsLandingUntilItsFrameIsDrawn();
    playerThatNeverSoughtHasNoLandingInProgress();
    landingWithoutProgressForTheStallTimeoutIsNoLongerInProgress();
    decodedFramesKeepASlowLandingInProgress();
    progressOfAnOlderSeekDoesNotKeepTheNewestLandingInProgress();
    takenSeekReportsTheTimeSinceTheDemuxerTookIt();
    olderSeekLandingAfterANewerTakeHasNoTimeSinceTaken();
    newerRequestNotYetTakenKeepsTheTakenSeeksTime();
    seekNotYetTakenHasNoTimeSinceTaken();
    playerThatNeverSoughtHasNoTimeSinceTaken();
    takenSeekWantsALandingUntilItsFrameLands();
    landingOfAnOlderSeekAfterANewerTakeStillWantsTheNewerLanding();
    playerThatNeverSoughtWantsNoLanding();
    test_P15_normal_freshDecoderTakesFirstKeyframeWithoutFlush();
    test_P15_normal_laterSeekFlushesBeforeItsKeyframeAndNeverAfter();
    test_P15_edge_newSeekDropsPacketsUntilItsKeyframe();
    test_P15_boundary_freshDecoderDropsLeadingNonKeyframes();
    test_P16_normal_freshAudioDecoderTakesItsFirstPacketWithoutFlush();
    test_P16_normal_audioFlushesOnTheFirstPacketOfASeekAndNeverAfter();
    test_P16_edge_everyBackToBackSeekFlushesOnce();

    std::printf("SeekController tests: all passed\n");
    return 0;
}
