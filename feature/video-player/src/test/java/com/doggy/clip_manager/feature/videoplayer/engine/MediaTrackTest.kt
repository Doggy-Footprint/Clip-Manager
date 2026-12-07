package com.doggy.clip_manager.feature.videoplayer.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTrackTest {
    @Test
    fun nativeTable_becomesTracksWithBlankLabelsAsNull() {
        val ids = intArrayOf(1, 0, 1, 0, 0, 2, 0, 1, 0, 0, 3, 1, 1, 0, 0, 4, 1, 0, 0, 0)
        val labels = arrayOf("eng", "", "kor", "Dub", "", "", "jpn", "PGS")

        assertEquals(
            listOf(
                MediaTrack(1, TrackKind.AUDIO, language = "eng", title = null, playable = true),
                MediaTrack(2, TrackKind.AUDIO, language = "kor", title = "Dub", playable = true),
                MediaTrack(3, TrackKind.SUBTITLE, language = null, title = null, playable = true),
                MediaTrack(4, TrackKind.SUBTITLE, language = "jpn", title = "PGS", playable = false),
            ),
            mediaTracks(ids, labels),
        )
    }

    @Test
    fun missingOrMismatchedTables_yieldOnlyCompleteTracks() {
        assertEquals(emptyList<MediaTrack>(), mediaTracks(null, emptyArray()))
        assertEquals(emptyList<MediaTrack>(), mediaTracks(intArrayOf(1, 0, 1, 0, 0), null))
        assertEquals(
            listOf(MediaTrack(1, TrackKind.AUDIO, language = "eng", title = null, playable = true)),
            mediaTracks(intArrayOf(1, 0, 1, 0, 0, 2, 0), arrayOf("eng", "", "kor")),
        )
    }

    @Test
    fun subtitleTracks_tellWhetherTheFileAsksToShowThem() {
        val ids = intArrayOf(3, 1, 1, 0, 0, 4, 1, 1, 1, 0, 5, 1, 1, 0, 1)
        val labels = arrayOf("eng", "", "kor", "", "eng", "Signs")

        assertEquals(
            listOf(
                MediaTrack(3, TrackKind.SUBTITLE, language = "eng", title = null, playable = true),
                MediaTrack(4, TrackKind.SUBTITLE, language = "kor", title = null, playable = true, isDefault = true),
                MediaTrack(5, TrackKind.SUBTITLE, language = "eng", title = "Signs", playable = true, forced = true),
            ),
            mediaTracks(ids, labels),
        )
    }
}
