package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.RecentPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackHistoryTest {
    private val film = mediaEntry("film.mp4", lengthMs = 100_000)

    private fun playback(name: String, positionMs: Long, atMs: Long = 1, fingerprint: String? = null) =
        RecentPlayback("/storage/emulated/0/Movies/$name", positionMs, atMs, fingerprint)

    @Test
    fun aCard_showsHowMuchOfItsFileWasPlayed() {
        val played = PlaybackHistory(listOf(playback("film.mp4", 40_000))).of(MediaCard(film))

        assertEquals(0.4f, played?.fraction)
        assertEquals(60_000L, played?.leftMs)
        assertNull(PlaybackHistory(listOf(playback("other.mp4", 40_000))).of(MediaCard(film)))
    }

    @Test
    fun watchState_isUnwatchedUntilAFewSecondsIn_andFinishedNearTheEnd() {
        assertEquals(WatchState.UNWATCHED, null.watchState)
        assertEquals(WatchState.UNWATCHED, Played(4_000, 100_000, 1).watchState)
        assertEquals(WatchState.STARTED, Played(5_000, 100_000, 1).watchState)
        assertEquals(WatchState.STARTED, Played(94_000, 100_000, 1).watchState)
        assertEquals(WatchState.FINISHED, Played(95_000, 100_000, 1).watchState)
    }

    @Test
    fun aMovedFile_isRecognisedByItsContent_andTheNewestPlaybackCounts() {
        val moved = MediaCard(film, FileInfo(fingerprint = "same"))
        val history = PlaybackHistory(listOf(playback("film.mp4", 10_000, atMs = 1), playback("before.mp4", 70_000, atMs = 2, fingerprint = "same")))

        assertEquals(70_000L, history.of(moved)?.positionMs)
    }

    @Test
    fun joinedFiles_countAsOneLength_fromTheOnePlayedLast() {
        val joined = MediaCard(listOf(30_000L, 50_000L, 20_000L).mapIndexed { index, length -> CardFile(mediaEntry("part$index.mp4", lengthMs = length)) })
        val history = PlaybackHistory(listOf(playback("part0.mp4", 29_000, atMs = 1), playback("part1.mp4", 10_000, atMs = 2)))

        assertEquals(Played(positionMs = 40_000, lengthMs = 100_000, atMs = 2), history.of(joined))
    }

    @Test
    fun aFileThatIsNearlyOver_isFinished_andOneBarelyStartedIsNotToGoOnWith() {
        assertTrue(Played(97_000, 100_000, 1).finished)
        assertEquals(1f, Played(97_000, 100_000, 1).fraction)
        assertEquals(listOf(false, true, false), listOf(2_000L, 50_000L, 97_000L).map { Played(it, 100_000, 1).unfinished })
    }
}
