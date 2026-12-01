package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SlowDetectorTest {

    @Test
    fun onProgress_C19_normal_wellWithinExpectedTimeIsNormal() {
        val detector = SlowDetector(expectedDurationMs = 10_000, startMs = 0)

        val state = detector.onProgress(5_000, 0.5f)

        assertEquals(SlowState.NORMAL, state)
    }

    @Test
    fun onProgress_C20_boundary_exactlyThreeTimesExpectedIsNormal() {
        val detector = SlowDetector(expectedDurationMs = 10_000, startMs = 0)

        val state = detector.onProgress(15_000, 0.5f)

        assertEquals(SlowState.NORMAL, state)
    }

    @Test
    fun onProgress_C20_boundary_justOverThreeTimesExpectedIsSlower() {
        val detector = SlowDetector(expectedDurationMs = 10_000, startMs = 0)

        val state = detector.onProgress(15_002, 0.5f)

        assertEquals(SlowState.SLOWER_THAN_EXPECTED, state)
    }

    @Test
    fun onProgress_C21_boundary_noProgressSince30000msIsStalled() {
        val detector = SlowDetector(expectedDurationMs = 1_000_000, startMs = 0)
        detector.onProgress(1_000, 0.1f)

        val state = detector.onProgress(31_000, 0.1f)

        assertEquals(SlowState.STALLED, state)
    }

    @Test
    fun onProgress_C21_boundary_noProgressSince29999msIsNormal() {
        val detector = SlowDetector(expectedDurationMs = 1_000_000, startMs = 0)
        detector.onProgress(1_000, 0.1f)

        val state = detector.onProgress(30_999, 0.1f)

        assertEquals(SlowState.NORMAL, state)
    }

    @Test
    fun onProgress_C22_edge_zeroFractionPastThreeTimesExpectedIsSlower() {
        val detector = SlowDetector(expectedDurationMs = 5_000, startMs = 0)

        val state = detector.onProgress(15_001, 0f)

        assertEquals(SlowState.SLOWER_THAN_EXPECTED, state)
    }

    @Test
    fun onProgress_C23_edge_stalledAndSlowerSimultaneouslyReportsStalled() {
        val detector = SlowDetector(expectedDurationMs = 5_000, startMs = 0)
        detector.onProgress(1_000, 0.1f)

        val state = detector.onProgress(31_000, 0.1f)

        assertEquals(SlowState.STALLED, state)
    }

    @Test
    fun onProgress_C24_normal_decreaseIsIgnoredForBothMaxFractionAndStallClock() {
        val detector = SlowDetector(expectedDurationMs = 10_000_000, startMs = 0)

        assertEquals(SlowState.NORMAL, detector.onProgress(1_000, 0.4f))
        assertEquals(SlowState.NORMAL, detector.onProgress(2_000, 0.3f))
        assertEquals(SlowState.NORMAL, detector.onProgress(30_999, 0.3f))
        assertEquals(SlowState.STALLED, detector.onProgress(31_000, 0.3f))
    }

    @Test
    fun onProgress_C25_error_negativeFractionThrowsAndLeavesStateUnchanged() {
        val detector = SlowDetector(expectedDurationMs = 1_000_000, startMs = 0)
        detector.onProgress(1_000, 0.5f)

        assertThrows(IllegalArgumentException::class.java) { detector.onProgress(2_000, -0.1f) }

        assertEquals(SlowState.STALLED, detector.onProgress(31_000, 0.5f))
    }

    @Test
    fun onProgress_C25_error_fractionAboveOneThrowsAndLeavesStateUnchanged() {
        val detector = SlowDetector(expectedDurationMs = 1_000_000, startMs = 0)
        detector.onProgress(1_000, 0.5f)

        assertThrows(IllegalArgumentException::class.java) { detector.onProgress(2_000, 1.5f) }

        assertEquals(SlowState.STALLED, detector.onProgress(31_000, 0.5f))
    }

    @Test
    fun onProgress_C25_error_nanFractionThrowsAndLeavesStateUnchanged() {
        val detector = SlowDetector(expectedDurationMs = 1_000_000, startMs = 0)
        detector.onProgress(1_000, 0.5f)

        assertThrows(IllegalArgumentException::class.java) { detector.onProgress(2_000, Float.NaN) }

        assertEquals(SlowState.STALLED, detector.onProgress(31_000, 0.5f))
    }
}
