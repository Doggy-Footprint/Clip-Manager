#include "Tracks.h"

#include <cassert>
#include <cstdio>
#include <vector>

using clip::AudioAdmission;
using clip::AudioTrackSelector;
using clip::PacketRoute;
using clip::StreamInfo;
using clip::StreamKind;
using clip::TrackTable;

namespace {

TrackTable twoAudioOneSubtitle() {
    return TrackTable(0, {
            {0, StreamKind::Video, true, "", ""},
            {1, StreamKind::Audio, true, "eng", ""},
            {2, StreamKind::Audio, true, "kor", "Dub"},
            {3, StreamKind::Subtitle, true, "", ""},
            {4, StreamKind::Subtitle, false, "jpn", "PGS"},
            {5, StreamKind::Other, false, "", ""},
    });
}

void test_P10_normal_tracksListAudioAndSubtitleStreamsInStreamOrder() {
    TrackTable table = twoAudioOneSubtitle();

    std::vector<int> indices;
    for (const StreamInfo &track : table.tracks()) indices.push_back(track.index);

    assert((indices == std::vector<int>{1, 2, 3, 4}));
    assert(table.tracks()[1].language == "kor");
    assert(table.tracks()[1].title == "Dub");
    assert(table.tracks()[2].kind == StreamKind::Subtitle);
    assert(!table.tracks()[3].playable);
}

void test_P10_normal_packetsRouteByStreamIndex() {
    TrackTable table = twoAudioOneSubtitle();

    assert(table.route(0) == PacketRoute::Video);
    assert(table.route(1) == PacketRoute::Audio);
    assert(table.route(2) == PacketRoute::Audio);
    assert(table.route(3) == PacketRoute::Subtitle);
}

void test_P10_edge_unplayableAndUnknownStreamsAreDropped() {
    TrackTable table = twoAudioOneSubtitle();

    assert(table.route(4) == PacketRoute::Drop);
    assert(table.route(5) == PacketRoute::Drop);
    assert(table.route(9) == PacketRoute::Drop);
    assert(table.route(-1) == PacketRoute::Drop);
}

void test_P10_normal_onlyPlayableAudioCanBeSelected() {
    TrackTable table = twoAudioOneSubtitle();

    assert(table.isPlayableAudio(2));
    assert(!table.isPlayableAudio(0));
    assert(!table.isPlayableAudio(3));
    assert(!table.isPlayableAudio(7));
}

void test_P10_edge_initialAudioFallsBackToTheFirstPlayableTrack() {
    TrackTable silentFirst(0, {
            {0, StreamKind::Video, true, "", ""},
            {1, StreamKind::Audio, false, "eng", ""},
            {2, StreamKind::Audio, true, "kor", ""},
    });

    assert(twoAudioOneSubtitle().initialAudio(2) == 2);
    assert(silentFirst.initialAudio(1) == 2);
    assert(silentFirst.initialAudio(-1) == 2);
    assert(TrackTable(0, {{0, StreamKind::Video, true, "", ""}}).initialAudio(-1) == -1);
}

void test_P10_normal_selectorDecodesOnlyTheSelectedStream() {
    AudioTrackSelector selector;
    selector.select(1);

    assert(selector.admit(1) == AudioAdmission::OpenThenDecode);
    assert(selector.admit(2) == AudioAdmission::Drop);
    assert(selector.admit(1) == AudioAdmission::Decode);
    assert(selector.admit(2) == AudioAdmission::Drop);
}

void test_P10_normal_switchingReopensOnTheFirstPacketOfTheNewStream() {
    AudioTrackSelector selector;
    selector.select(1);
    selector.admit(1);

    selector.select(2);

    assert(selector.selected() == 2);
    assert(selector.admit(1) == AudioAdmission::Drop);
    assert(selector.admit(2) == AudioAdmission::OpenThenDecode);
    assert(selector.admit(2) == AudioAdmission::Decode);
}

void test_P10_edge_switchingBackAndForthBeforeAPacketArrivesOpensOnce() {
    AudioTrackSelector selector;
    selector.select(1);
    selector.admit(1);

    selector.select(2);
    selector.select(1);

    assert(selector.admit(2) == AudioAdmission::Drop);
    assert(selector.admit(1) == AudioAdmission::Decode);
}

void test_P10_boundary_noSelectionDropsEveryPacket() {
    AudioTrackSelector selector;

    assert(selector.selected() == -1);
    assert(selector.admit(1) == AudioAdmission::Drop);
}

}

int main() {
    test_P10_normal_tracksListAudioAndSubtitleStreamsInStreamOrder();
    test_P10_normal_packetsRouteByStreamIndex();
    test_P10_edge_unplayableAndUnknownStreamsAreDropped();
    test_P10_normal_onlyPlayableAudioCanBeSelected();
    test_P10_edge_initialAudioFallsBackToTheFirstPlayableTrack();
    test_P10_normal_selectorDecodesOnlyTheSelectedStream();
    test_P10_normal_switchingReopensOnTheFirstPacketOfTheNewStream();
    test_P10_edge_switchingBackAndForthBeforeAPacketArrivesOpensOnce();
    test_P10_boundary_noSelectionDropsEveryPacket();

    std::printf("Tracks tests: all passed\n");
    return 0;
}
