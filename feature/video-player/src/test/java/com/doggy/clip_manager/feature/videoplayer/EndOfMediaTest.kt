package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndOfMediaTest {
    @Test
    fun endAction_coversEveryModeWithAndWithoutNext() {
        val table = mapOf(
            (RepeatMode.OFF to true) to EndAction.NEXT,
            (RepeatMode.OFF to false) to EndAction.STOP,
            (RepeatMode.ONE to true) to EndAction.REPLAY,
            (RepeatMode.ONE to false) to EndAction.REPLAY,
            (RepeatMode.ALL to true) to EndAction.NEXT,
            (RepeatMode.ALL to false) to EndAction.FIRST,
        )

        assertEquals(RepeatMode.entries.size * 2, table.size)
        table.forEach { (input, expected) ->
            assertEquals("mode=${input.first} hasNext=${input.second}", expected, endAction(input.first, input.second))
        }
    }

    @Test
    fun reachedEnd_playingAndStalledOnTheLastFrame() {
        assertTrue(reachedEnd(previousPositionMs = 59_967, positionMs = 59_967, durationMs = 60_000, isPlaying = true, isSeeking = false))
    }

    @Test
    fun reachedEnd_notWhileStillAdvancingNearTheEnd() {
        assertFalse(reachedEnd(previousPositionMs = 59_700, positionMs = 59_900, durationMs = 60_000, isPlaying = true, isSeeking = false))
    }

    @Test
    fun reachedEnd_notWhenPausedAtTheEnd() {
        assertFalse(reachedEnd(previousPositionMs = 60_000, positionMs = 60_000, durationMs = 60_000, isPlaying = false, isSeeking = false))
    }

    @Test
    fun reachedEnd_notWhenStalledFarFromTheEnd() {
        assertFalse(reachedEnd(previousPositionMs = 30_000, positionMs = 30_000, durationMs = 60_000, isPlaying = true, isSeeking = false))
    }

    @Test
    fun reachedEnd_neverForUnknownDuration() {
        assertFalse(reachedEnd(previousPositionMs = 0, positionMs = 0, durationMs = 0, isPlaying = true, isSeeking = false))
    }

    @Test
    fun reachedEnd_notWhileASkipIntoTheLastSecondWaitsForItsFrame() {
        assertFalse(reachedEnd(previousPositionMs = 60_000, positionMs = 60_000, durationMs = 60_000, isPlaying = true, isSeeking = true))
    }

    @Test
    fun isAtEnd_notWhileASeekToTheEndWaitsForItsFrame() {
        assertFalse(isAtEnd(positionMs = 60_000, durationMs = 60_000, isSeeking = true))
    }

    @Test
    fun isAtEnd_withinOneSecondOfDurationOnly() {
        assertTrue(isAtEnd(positionMs = 59_000, durationMs = 60_000, isSeeking = false))
        assertFalse(isAtEnd(positionMs = 58_999, durationMs = 60_000, isSeeking = false))
    }
}
