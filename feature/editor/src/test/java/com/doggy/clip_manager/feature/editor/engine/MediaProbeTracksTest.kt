package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Test

private const val SEC = 1_000_000L

class MediaProbeTracksTest {

    @Test
    fun aClipWhoseAudioEndsEarlyLastsAsLongAsItsVideo() {
        val pick = pickTracks(listOf(TrackSummary("video/avc", 10 * SEC), TrackSummary("audio/mp4a-latm", 8 * SEC)))

        assertEquals(10 * SEC, pick.durationUs)
    }

    @Test
    fun aClipWhoseAudioRunsPastTheVideoLastsAsLongAsItsAudio() {
        val pick = pickTracks(listOf(TrackSummary("audio/mp4a-latm", 12 * SEC), TrackSummary("video/avc", 10 * SEC)))

        assertEquals(12 * SEC, pick.durationUs)
    }

    @Test
    fun theFirstVideoTrackAndEveryAudioTrackAreUsed() {
        val pick = pickTracks(
            listOf(
                TrackSummary("audio/mp4a-latm", 5 * SEC),
                TrackSummary("video/hevc", 5 * SEC),
                TrackSummary("video/avc", 5 * SEC),
                TrackSummary("audio/opus", 5 * SEC),
            ),
        )

        assertEquals(TrackPick(durationUs = 5 * SEC, videoTrack = 1, audioTracks = listOf(0, 3)), pick)
    }

    @Test
    fun aTrackWithoutATypeNeitherCountsNorGetsPicked() {
        val pick = pickTracks(listOf(TrackSummary(null, 60 * SEC), TrackSummary("video/avc", 9 * SEC), TrackSummary("audio/mp4a-latm", null)))

        assertEquals(TrackPick(durationUs = 9 * SEC, videoTrack = 1, audioTracks = listOf(2)), pick)
    }
}
