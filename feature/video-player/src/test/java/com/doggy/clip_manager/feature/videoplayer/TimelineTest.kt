package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {
    private val timeline = Timeline(
        listOf(TimelineFile("/v/1.mp4", 10_000, "one"), TimelineFile("/v/2.mp4", 5_000, "two"), TimelineFile("/v/3.mp4", 20_000, "three")),
    )

    @Test
    fun totalLength_isTheSumOfEveryFile() {
        assertEquals(35_000L, timeline.durationMs)
        assertEquals(0L, Timeline().durationMs)
    }

    @Test
    fun aPositionInsideAFile_isMeasuredFromThatFilesStart() {
        assertEquals(FilePosition(0, 0), timeline.locate(0))
        assertEquals(FilePosition(0, 9_999), timeline.locate(9_999))
        assertEquals(FilePosition(1, 4_999), timeline.locate(14_999))
        assertEquals(FilePosition(2, 1), timeline.locate(15_001))
    }

    @Test
    fun aPositionExactlyBetweenTwoFiles_isTheStartOfTheNextFile() {
        assertEquals(FilePosition(1, 0), timeline.locate(10_000))
        assertEquals(FilePosition(2, 0), timeline.locate(15_000))
    }

    @Test
    fun theVeryEnd_isTheEndOfTheLastFile_andBeforeTheStartIsTheStart() {
        assertEquals(FilePosition(2, 20_000), timeline.locate(35_000))
        assertEquals(FilePosition(0, 0), timeline.locate(-1))
    }

    @Test
    fun groupPosition_countsTheFilesBefore_andNeverRunsPastTheFileItIsIn() {
        assertEquals(10_000L, timeline.groupPosition(FilePosition(0, 10_000)))
        assertEquals(10_000L, timeline.groupPosition(FilePosition(0, 10_040)))
        assertEquals(12_500L, timeline.groupPosition(FilePosition(1, 2_500)))
        assertEquals(15_000L, timeline.groupPosition(FilePosition(2, 0)))
    }

    @Test
    fun everyPosition_survivesTheWayThereAndBack() {
        (0L..35_000L step 250).forEach { assertEquals(it, timeline.groupPosition(timeline.locate(it))) }
    }

    @Test
    fun aFileWithoutALength_isNeverSoughtInto() {
        val withEmpty = Timeline(listOf(TimelineFile("/v/1.mp4", 4_000), TimelineFile("/v/broken.mp4", 0), TimelineFile("/v/3.mp4", 6_000)))

        assertEquals(FilePosition(2, 0), withEmpty.locate(4_000))
    }

    @Test
    fun aSingleFileOfUnknownLength_keepsThePositionItWasGiven() {
        assertEquals(FilePosition(0, 1_500), Timeline(listOf(TimelineFile("/v/live.ts", 0))).locate(1_500))
    }

    @Test
    fun aRangeOverTheBoundary_isCutToTheFile() {
        assertEquals(8_000L..10_000L, timeline.rangeWithin(0, 8_000, 12_000))
        assertEquals(0L..2_000L, timeline.rangeWithin(1, 8_000, 12_000))
        assertNull(timeline.rangeWithin(2, 8_000, 12_000))
        assertNull(timeline.rangeWithin(1, 8_000, 10_000))
    }

    @Test
    fun aRangePastTheEndOfTheLastFile_stopsAtItsEnd() {
        assertEquals(19_000L..20_000L, timeline.rangeWithin(2, 34_000, 35_040))
    }

    @Test
    fun aRenamedFile_keepsItsPlace_butAReorderedGroupDoesNot() {
        val renamed = timeline.copy(files = timeline.files.map { it.copy(path = it.path.replace("2", "two")) })

        assertTrue(timeline.hasSameSpansAs(renamed))
        assertFalse(timeline.hasSameSpansAs(Timeline(timeline.files.reversed())))
    }
}
