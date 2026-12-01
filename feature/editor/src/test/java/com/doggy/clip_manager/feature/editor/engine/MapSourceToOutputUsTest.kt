package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val S = 1_000_000L

class MapSourceToOutputUsTest {

    private fun spec(keeps: List<TimeRange>, speeds: List<SpeedRange> = emptyList()) = EditSpec(
        inputPath = "/movies/a.mp4",
        keepRanges = keeps,
        cutMode = CutMode.PRECISE,
        effects = EditEffects(speeds = speeds),
    )

    private val twoKeeps = spec(listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)))

    @Test fun map_C19_keep1x_firstKeep() = assertEquals(5 * S, mapSourceToOutputUs(twoKeeps, 5 * S))

    @Test fun map_C19_secondKeep_addsEarlierKeepLength() = assertEquals(15 * S, mapSourceToOutputUs(twoKeeps, 25 * S))

    @Test fun map_C20_keepEndIsExclusive() = assertNull(mapSourceToOutputUs(twoKeeps, 10 * S))

    @Test fun map_C20_secondKeepStartInclusive() = assertEquals(10 * S, mapSourceToOutputUs(twoKeeps, 20 * S))

    @Test fun map_C20_gapJustBeforeSecondKeepIsNull() = assertNull(mapSourceToOutputUs(twoKeeps, 19_999_999))

    @Test fun map_C20_lastKeepEndIsNull() = assertNull(mapSourceToOutputUs(twoKeeps, 30 * S))

    @Test fun map_V15_gapMiddleIsNull() = assertNull(mapSourceToOutputUs(twoKeeps, 15 * S))

    @Test fun map_V15_beforeFirstKeepStartIsNull() = assertNull(mapSourceToOutputUs(twoKeeps, -1))

    @Test fun map_V15_firstKeepStartIsZero() = assertEquals(0L, mapSourceToOutputUs(twoKeeps, 0))

    @Test fun map_V15_firstKeepStartPlusOne() = assertEquals(1L, mapSourceToOutputUs(twoKeeps, 1))

    @Test fun map_V15_firstKeepEndMinusOne() = assertEquals(10 * S - 1, mapSourceToOutputUs(twoKeeps, 10 * S - 1))

    @Test fun map_V15_firstKeepEndPlusOneIsNull() = assertNull(mapSourceToOutputUs(twoKeeps, 10 * S + 1))

    @Test fun map_V15_secondKeepStartPlusOne() = assertEquals(10 * S + 1, mapSourceToOutputUs(twoKeeps, 20 * S + 1))

    @Test fun map_V15_secondKeepEndMinusOne() = assertEquals(20 * S - 1, mapSourceToOutputUs(twoKeeps, 30 * S - 1))

    @Test fun map_V15_afterLastKeepEndPlusOneIsNull() = assertNull(mapSourceToOutputUs(twoKeeps, 30 * S + 1))

    private val fast = spec(listOf(TimeRange(0, 10 * S)), listOf(SpeedRange(TimeRange(2 * S, 4 * S), 2f)))

    @Test fun map_C21_insideFastSegment_3s() = assertEquals(2_500_000L, mapSourceToOutputUs(fast, 3 * S))

    @Test fun map_C21_afterFastSegment_6s() = assertEquals(5 * S, mapSourceToOutputUs(fast, 6 * S))

    @Test fun map_V15_speedStartMinusOne() = assertEquals(2 * S - 1, mapSourceToOutputUs(fast, 2 * S - 1))

    @Test fun map_V15_speedStart() = assertEquals(2 * S, mapSourceToOutputUs(fast, 2 * S))

    @Test fun map_V15_speedStartPlusOneFloorsHalfMicrosecond() = assertEquals(2 * S, mapSourceToOutputUs(fast, 2 * S + 1))

    @Test fun map_V15_speedStartPlusTwo() = assertEquals(2 * S + 1, mapSourceToOutputUs(fast, 2 * S + 2))

    @Test fun map_V15_speedEndMinusOneFloors() = assertEquals(2_999_999L, mapSourceToOutputUs(fast, 4 * S - 1))

    @Test fun map_V15_speedEnd() = assertEquals(3 * S, mapSourceToOutputUs(fast, 4 * S))

    @Test fun map_V15_speedEndPlusOne() = assertEquals(3 * S + 1, mapSourceToOutputUs(fast, 4 * S + 1))

    @Test fun map_V15_keepEndMinusOneAfterSpeed() = assertEquals(9 * S - 1, mapSourceToOutputUs(fast, 10 * S - 1))

    private val slow = spec(listOf(TimeRange(0, 10 * S)), listOf(SpeedRange(TimeRange(2 * S, 4 * S), 0.5f)))

    @Test fun map_C22_afterSlowSegment_4s() = assertEquals(6 * S, mapSourceToOutputUs(slow, 4 * S))

    @Test fun map_V15_insideSlowSegment_3s() = assertEquals(4 * S, mapSourceToOutputUs(slow, 3 * S))

    @Test fun map_V15_slowSegmentStartPlusOneDoubles() = assertEquals(2 * S + 2, mapSourceToOutputUs(slow, 2 * S + 1))

    @Test fun map_V15_slowSegmentEndMinusOne() = assertEquals(6 * S - 2, mapSourceToOutputUs(slow, 4 * S - 1))

    private val speedInSecond = spec(
        listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)),
        listOf(SpeedRange(TimeRange(22 * S, 24 * S), 2f)),
    )

    @Test fun map_V15_secondKeepSpeed_25s() = assertEquals(14 * S, mapSourceToOutputUs(speedInSecond, 25 * S))

    @Test fun map_V15_secondKeepSpeed_23s() = assertEquals(12_500_000L, mapSourceToOutputUs(speedInSecond, 23 * S))

    @Test fun map_V15_speedInSecondKeepDoesNotAffectFirstKeep() = assertEquals(5 * S, mapSourceToOutputUs(speedInSecond, 5 * S))

    private val speedInFirst = spec(
        listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)),
        listOf(SpeedRange(TimeRange(2 * S, 4 * S), 2f)),
    )

    @Test fun map_E3_laterKeepAfterEarlierSpeed_22s() = assertEquals(11 * S, mapSourceToOutputUs(speedInFirst, 22 * S))

    @Test fun map_E3_laterKeepStart_20s() = assertEquals(9 * S, mapSourceToOutputUs(speedInFirst, 20 * S))

    @Test fun map_E3_laterKeepStartMinusOneIsNull() = assertNull(mapSourceToOutputUs(speedInFirst, 20 * S - 1))

    @Test fun map_E3_laterKeepStartPlusOne() = assertEquals(9 * S + 1, mapSourceToOutputUs(speedInFirst, 20 * S + 1))

    @Test fun map_E3_laterKeepEndMinusOne() = assertEquals(19 * S - 1, mapSourceToOutputUs(speedInFirst, 30 * S - 1))

    private val twoSpeeds = spec(
        listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)),
        listOf(SpeedRange(TimeRange(S, 3 * S), 2f), SpeedRange(TimeRange(5 * S, 7 * S), 0.5f)),
    )

    @Test fun map_E3_twoSpeeds_insideFirstFast_2s() = assertEquals(1_500_000L, mapSourceToOutputUs(twoSpeeds, 2 * S))

    @Test fun map_E3_twoSpeeds_betweenSegments_4s() = assertEquals(3 * S, mapSourceToOutputUs(twoSpeeds, 4 * S))

    @Test fun map_E3_twoSpeeds_insideSlow_6s() = assertEquals(6 * S, mapSourceToOutputUs(twoSpeeds, 6 * S))

    @Test fun map_E3_twoSpeeds_afterBoth_8s() = assertEquals(9 * S, mapSourceToOutputUs(twoSpeeds, 8 * S))

    @Test fun map_E3_twoSpeeds_secondKeepOffsetIsSumOfBoth_25s() = assertEquals(16 * S, mapSourceToOutputUs(twoSpeeds, 25 * S))
}
