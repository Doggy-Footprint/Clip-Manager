#include "SubtitleCues.h"

#include <cassert>
#include <cstdio>
#include <string>

using clip::SubtitleCues;
using clip::assEventText;

namespace {

void addTwoCues(SubtitleCues *cues) {
    cues->add(3, {500, 3000, "First subtitle line"});
    cues->add(3, {3500, 6000, "두 번째 자막"});
}

void test_P10_normal_textAtShowsTheCueCoveringThePosition() {
    SubtitleCues cues;
    addTwoCues(&cues);

    assert(cues.textAt(3, 1000) == "First subtitle line");
    assert(cues.textAt(3, 4000) == "두 번째 자막");
}

void test_P10_boundary_cueStartIsInclusiveAndEndIsExclusive() {
    SubtitleCues cues;
    addTwoCues(&cues);

    assert(cues.textAt(3, 499).empty());
    assert(cues.textAt(3, 500) == "First subtitle line");
    assert(cues.textAt(3, 2999) == "First subtitle line");
    assert(cues.textAt(3, 3000).empty());
}

void test_P10_normal_overlappingCuesJoinInStartOrder() {
    SubtitleCues cues;
    cues.add(3, {2000, 6000, "late"});
    cues.add(3, {1000, 5000, "early"});

    assert(cues.textAt(3, 3000) == "early\nlate");
}

void test_P10_edge_reReadingTheSamePacketsAfterASeekDoesNotRepeatACue() {
    SubtitleCues cues;
    addTwoCues(&cues);
    cues.add(3, {500, 3000, "First subtitle line"});

    assert(cues.textAt(3, 1000) == "First subtitle line");
}

void test_P10_normal_eachStreamKeepsItsOwnCues() {
    SubtitleCues cues;
    addTwoCues(&cues);
    cues.add(5, {0, 10000, "other track"});

    assert(cues.textAt(5, 1000) == "other track");
    assert(cues.textAt(3, 1000) == "First subtitle line");
    assert(cues.textAt(4, 1000).empty());
}

void test_P10_edge_emptyOrBackwardCuesAreIgnored() {
    SubtitleCues cues;
    cues.add(3, {1000, 2000, ""});
    cues.add(3, {3000, 3000, "zero length"});
    cues.add(3, {5000, 4000, "backward"});

    assert(cues.textAt(3, 1500).empty());
    assert(cues.textAt(3, 3000).empty());
    assert(cues.textAt(3, 4500).empty());
}

void test_P10_normal_assEventKeepsOnlyTheTextField() {
    assert(assEventText("0,0,Default,,0,0,0,,First subtitle line") == "First subtitle line");
    assert(assEventText("12,0,Default,Speaker,10,10,20,,Hello, world") == "Hello, world");
}

void test_P10_normal_assEventDropsOverrideBlocksAndMapsBreaks() {
    assert(assEventText("0,0,Default,,0,0,0,,{\\i1}italic{\\i0} text") == "italic text");
    assert(assEventText("0,0,Default,,0,0,0,,line one\\Nline two") == "line one\nline two");
    assert(assEventText("0,0,Default,,0,0,0,,soft\\nbreak") == "soft\nbreak");
    assert(assEventText("0,0,Default,,0,0,0,,hard\\hspace") == "hard space");
}

void test_P10_edge_assEventTrimsSurroundingBreaksAndRejectsMissingFields() {
    assert(assEventText("0,0,Default,,0,0,0,,\\Nbottom line\\N") == "bottom line");
    assert(assEventText("0,0,Default,,0,0,0,,{\\an8}").empty());
    assert(assEventText("not an ass event").empty());
}

}

int main() {
    test_P10_normal_textAtShowsTheCueCoveringThePosition();
    test_P10_boundary_cueStartIsInclusiveAndEndIsExclusive();
    test_P10_normal_overlappingCuesJoinInStartOrder();
    test_P10_edge_reReadingTheSamePacketsAfterASeekDoesNotRepeatACue();
    test_P10_normal_eachStreamKeepsItsOwnCues();
    test_P10_edge_emptyOrBackwardCuesAreIgnored();
    test_P10_normal_assEventKeepsOnlyTheTextField();
    test_P10_normal_assEventDropsOverrideBlocksAndMapsBreaks();
    test_P10_edge_assEventTrimsSurroundingBreaksAndRejectsMissingFields();

    std::printf("SubtitleCues tests: all passed\n");
    return 0;
}
