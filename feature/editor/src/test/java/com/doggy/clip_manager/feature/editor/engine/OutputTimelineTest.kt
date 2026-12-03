package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Test

private const val SEC = 1_000_000L

class OutputTimelineTest {

    private fun segment(startSec: Long, endSec: Long, speed: Float) =
        EditSegment(TimeRange(startSec * SEC, endSec * SEC), speed, horizontalFlip = false, verticalFlip = false)

    private fun caption(startUs: Long, endUs: Long) = TextOverlay("caption", TimeRange(startUs, endUs), "hello")

    @Test
    fun fastCut_eachKeptRangeStartsInTheOutputWhereThePreviousOneEnded() {
        val ranges = listOf(TimeRange(1 * SEC, 3 * SEC), TimeRange(5 * SEC, 8 * SEC), TimeRange(10 * SEC, 11 * SEC))

        assertEquals(listOf(0L, 2 * SEC, 5 * SEC, 6 * SEC), EditPlanner.outputBoundariesUs(ranges))
    }

    @Test
    fun fastCut_aSingleRangeRunsFromZeroToItsLength() {
        assertEquals(listOf(0L, 4 * SEC), EditPlanner.outputBoundariesUs(listOf(TimeRange(6 * SEC, 10 * SEC))))
    }

    @Test
    fun speedSegments_anOverlayLandsInEachSegmentAtItsPlaceInTheSpedUpOutput() {
        val segments = listOf(segment(0, 4, speed = 2f), segment(4, 6, speed = 1f), segment(6, 8, speed = 0.5f))

        val perSegment = EditPlanner.overlaysBySegment(segments, listOf(caption(1 * SEC, 5 * SEC)), outputOffsetStartUs = 0L)

        assertEquals(
            listOf(
                listOf(TimeRange(1 * SEC, 2 * SEC)),
                listOf(TimeRange(0L, 2 * SEC)),
                listOf(TimeRange(0L, 1 * SEC)),
            ),
            perSegment.map { overlays -> overlays.map { it.range } },
        )
    }

    @Test
    fun speedSegments_anOverlayOutsideASegmentIsLeftOutOfIt() {
        val segments = listOf(segment(0, 4, speed = 2f), segment(4, 8, speed = 1f))

        val perSegment = EditPlanner.overlaysBySegment(segments, listOf(caption(3 * SEC, 4 * SEC)), outputOffsetStartUs = 0L)

        assertEquals(listOf(emptyList(), listOf(TimeRange(1 * SEC, 2 * SEC))), perSegment.map { overlays -> overlays.map { it.range } })
    }

    @Test
    fun segmentExport_aSegmentExportedOnItsOwnSeesTheOverlayAtItsPlaceInTheWholeOutput() {
        val perSegment = EditPlanner.overlaysBySegment(
            listOf(segment(10, 16, speed = 2f)),
            listOf(caption(4 * SEC, 6 * SEC)),
            outputOffsetStartUs = 5 * SEC,
        )

        assertEquals(listOf(listOf(TimeRange(0L, 1 * SEC))), perSegment.map { overlays -> overlays.map { it.range } })
    }
}
