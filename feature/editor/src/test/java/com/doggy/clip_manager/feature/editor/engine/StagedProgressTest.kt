package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StagedProgressTest {

    @Test
    fun overall_lastStageRestartingAtZeroNeverGoesBack() {
        val progress = StagedProgress(listOf(5_000L, 5_000L, 2_000L))
        val reports = listOf(0 to 0f, 0 to 0.6f, 0 to 1f, 1 to 0f, 1 to 0.73f, 2 to 0f, 2 to 0.03f, 2 to 0.5f, 2 to 1f)

        val overall = reports.map { (stage, fraction) -> progress.overall(stage, fraction) }

        overall.zipWithNext().forEach { (before, after) ->
            assertTrue("progress went back from $before to $after in $overall", after >= before)
        }
        assertEquals(1f, overall.last(), 0f)
    }

    @Test
    fun overall_eachStageCountsByItsExpectedShare() {
        val progress = StagedProgress(listOf(6_000L, 2_000L, 2_000L))

        assertEquals(0.3f, progress.overall(0, 0.5f), 1e-6f)
        assertEquals(0.6f, progress.overall(1, 0f), 1e-6f)
        assertEquals(0.9f, progress.overall(2, 0.5f), 1e-6f)
    }

    @Test
    fun slowDetector_doesNotReportStallWhileConcatStageAdvances() {
        val progress = StagedProgress(listOf(10_000L, 10_000L, 4_000L))
        val detector = SlowDetector(expectedDurationMs = 1_000_000, startMs = 0)
        val concatStage = 2
        var nowMs = 0L
        val states = mutableListOf<SlowState>()
        for (stage in 0 until concatStage) {
            for (step in 0..10) {
                states += detector.onProgress(nowMs, progress.overall(stage, step / 10f))
                nowMs += 500
            }
        }
        for (second in 0..60) {
            states += detector.onProgress(nowMs, progress.overall(concatStage, second / 100f))
            nowMs += 1_000
        }

        assertFalse("stall reported while concat advanced: $states", SlowState.STALLED in states)
    }

    @Test
    fun init_rejectsStagesWithoutPositiveTotalWeight() {
        assertThrows(IllegalArgumentException::class.java) { StagedProgress(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { StagedProgress(listOf(0L, 0L)) }
    }
}
