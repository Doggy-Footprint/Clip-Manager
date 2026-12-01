package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumePositionTest {
    private val durationMs = 600_000L

    @Test
    fun middle_resumesAtTheSavedPosition() {
        assertEquals(312_500L, resumePositionMs(lastPositionMs = 312_500, durationMs = durationMs))
    }

    @Test
    fun neverPlayed_startsAtZero() {
        assertEquals(0L, resumePositionMs(lastPositionMs = null, durationMs = durationMs))
    }

    @Test
    fun nearStart_startsAtZero() {
        assertEquals(0L, resumePositionMs(lastPositionMs = 4_999, durationMs = durationMs))
    }

    @Test
    fun fiveSecondsIn_resumes() {
        assertEquals(5_000L, resumePositionMs(lastPositionMs = 5_000, durationMs = durationMs))
    }

    @Test
    fun nearEnd_startsAtZero() {
        assertEquals(0L, resumePositionMs(lastPositionMs = durationMs - 4_999, durationMs = durationMs))
    }

    @Test
    fun finished_startsAtZero() {
        assertEquals(0L, resumePositionMs(lastPositionMs = durationMs, durationMs = durationMs))
        assertEquals(0L, resumePositionMs(lastPositionMs = durationMs - 33, durationMs = durationMs))
    }

    @Test
    fun savedPastTheDuration_startsAtZero() {
        assertEquals(0L, resumePositionMs(lastPositionMs = durationMs + 10_000, durationMs = durationMs))
    }

    @Test
    fun unknownDuration_startsAtZero() {
        assertEquals(0L, resumePositionMs(lastPositionMs = 120_000, durationMs = 0))
    }
}
