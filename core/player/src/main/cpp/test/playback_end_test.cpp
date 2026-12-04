#include "PlaybackEnd.h"

#include <cassert>
#include <cstdio>

using clip::PlaybackEnd;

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

}

int main() {
    aSilentVideoEndsOnceItsLastFrameIsShown();
    soundThatOutlastsThePictureEndsWhenTheClockPassesItsLastSample();
    pictureThatOutlastsTheSoundEndsWithItsLastFrame();
    soundThatHadNothingLeftToPlayEndsAtOnce();
    aSeekAfterTheEndStartsPlayingAgain();
    endsFromAnOlderSeekNeverCount();
    std::puts("PlaybackEnd tests: all passed");
    return 0;
}
