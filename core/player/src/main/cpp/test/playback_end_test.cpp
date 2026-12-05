#include "PlaybackEnd.h"

#include <cassert>
#include <cstdio>
#include <optional>

using clip::PlaybackEnd;
using clip::SeekController;
using clip::SeekMode;
using clip::SeekRequest;

namespace {

void aSilentVideoEndsOnceItsLastFrameIsShown() {
    PlaybackEnd end(false);
    assert(!end.ended(1, 9.9));
    end.videoEnded(1);
    assert(end.ended(1, 9.9));
}

void soundThatOutlastsThePictureEndsWhenTheClockPassesItsLastSample() {
    PlaybackEnd end(true);
    end.videoEnded(1);
    end.audioEnded(1, 13.0);
    assert(!end.ended(1, 10.0));
    assert(!end.ended(1, 12.99));
    assert(end.ended(1, 13.0));
}

void pictureThatOutlastsTheSoundEndsWithItsLastFrame() {
    PlaybackEnd end(true);
    end.audioEnded(1, 8.0);
    assert(!end.ended(1, 9.0));
    end.videoEnded(1);
    assert(end.ended(1, 10.0));
}

void soundThatHadNothingLeftToPlayEndsAtOnce() {
    PlaybackEnd end(true);
    end.audioEnded(1, PlaybackEnd::kNoSamples);
    end.videoEnded(1);
    assert(end.ended(1, 0.0));
}

void aSeekAfterTheEndStartsPlayingAgain() {
    PlaybackEnd end(true);
    end.videoEnded(1);
    end.audioEnded(1, 13.0);
    assert(end.ended(1, 13.0));
    assert(!end.ended(2, 13.0));
}

void endsFromAnOlderSeekNeverCount() {
    PlaybackEnd end(true);
    end.videoEnded(2);
    end.audioEnded(1, 13.0);
    assert(!end.ended(2, 20.0));
    end.audioEnded(2, 13.0);
    assert(end.ended(2, 20.0));
}

uint64_t playToTheEndOfASoundThatOutlastsThePicture(SeekController &seeks, PlaybackEnd &end) {
    uint64_t opened = seeks.request(0, SeekMode::Exact);
    seeks.take();
    seeks.markRendered(opened);
    end.videoEnded(opened);
    end.audioEnded(opened, 13.0);
    assert(end.ended(seeks.generation(), 13.0));
    return opened;
}

void anEndedFileStaysEndedAtItsEndAcrossASurfaceRestore() {
    SeekController seeks;
    PlaybackEnd end(true);
    playToTheEndOfASoundThatOutlastsThePicture(seeks, end);

    uint64_t restored = end.restore(seeks, 9966, 13000, 13.0);
    std::optional<SeekRequest> redraw = seeks.take();
    assert(redraw.has_value() && redraw->positionMs == 13000);
    assert(end.ended(seeks.generation(), 13.0));
    assert(seeks.positionMs(9966) == 13000);

    seeks.markRendered(restored);
    assert(end.ended(seeks.generation(), 9.966));
    end.audioEnded(restored, PlaybackEnd::kNoSamples);
    end.videoEnded(restored);
    assert(end.ended(seeks.generation(), 9.966));
}

void aSeekAfterARestoredEndStartsPlayingAgain() {
    SeekController seeks;
    PlaybackEnd end(true);
    playToTheEndOfASoundThatOutlastsThePicture(seeks, end);
    end.restore(seeks, 9966, 13000, 13.0);

    seeks.request(0, SeekMode::Exact);
    assert(!end.ended(seeks.generation(), 13.0));
}

void aRestoreBeforeTheEndRedrawsTheRenderedFrame() {
    SeekController seeks;
    PlaybackEnd end(true);
    uint64_t opened = seeks.request(0, SeekMode::Exact);
    seeks.take();
    seeks.markRendered(opened);

    end.restore(seeks, 4200, 13000, 4.2);
    std::optional<SeekRequest> redraw = seeks.take();
    assert(redraw.has_value() && redraw->positionMs == 4200);
    assert(!end.ended(seeks.generation(), 4.2));
}

}

int main() {
    aSilentVideoEndsOnceItsLastFrameIsShown();
    soundThatOutlastsThePictureEndsWhenTheClockPassesItsLastSample();
    pictureThatOutlastsTheSoundEndsWithItsLastFrame();
    soundThatHadNothingLeftToPlayEndsAtOnce();
    aSeekAfterTheEndStartsPlayingAgain();
    endsFromAnOlderSeekNeverCount();
    anEndedFileStaysEndedAtItsEndAcrossASurfaceRestore();
    aSeekAfterARestoredEndStartsPlayingAgain();
    aRestoreBeforeTheEndRedrawsTheRenderedFrame();
    std::puts("PlaybackEnd tests: all passed");
    return 0;
}
