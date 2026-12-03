package com.doggy.clip_manager.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTrackTest {
    @Test
    fun nativeTable_becomesTracksWithBlankLabelsAsNull() {
        val ids = intArrayOf(1, 0, 1, 2, 0, 1, 3, 1, 1, 4, 1, 0)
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
        assertEquals(emptyList<MediaTrack>(), mediaTracks(intArrayOf(1, 0, 1), null))
        assertEquals(
            listOf(MediaTrack(1, TrackKind.AUDIO, language = "eng", title = null, playable = true)),
            mediaTracks(intArrayOf(1, 0, 1, 2, 0), arrayOf("eng", "", "kor")),
        )
    }
}
