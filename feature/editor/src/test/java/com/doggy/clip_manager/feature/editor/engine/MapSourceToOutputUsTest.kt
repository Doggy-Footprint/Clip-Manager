package com.doggy.clip_manager.feature.editor.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

private const val S = 1_000_000L

@RunWith(Parameterized::class)
class MapSourceToOutputUsTest(
    private val label: String,
    private val spec: EditSpec,
    private val sourceUs: Long,
    private val expectedOutputUs: Long?,
) {

    @Test
    fun mapSourceToOutputUs_givesTheOutputTimeOrNullWhenTheSourceTimeIsCut() {
        assertEquals(label, expectedOutputUs, mapSourceToOutputUs(spec, sourceUs))
    }

    companion object {
        private fun spec(keeps: List<TimeRange>, speeds: List<SpeedRange> = emptyList()) = EditSpec(
            inputPath = "/movies/a.mp4",
            keepRanges = keeps,
            cutMode = CutMode.PRECISE,
            effects = EditEffects(speeds = speeds),
        )

        private val twoKeeps = spec(listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)))

        private val fast = spec(listOf(TimeRange(0, 10 * S)), listOf(SpeedRange(TimeRange(2 * S, 4 * S), 2f)))

        private val slow = spec(listOf(TimeRange(0, 10 * S)), listOf(SpeedRange(TimeRange(2 * S, 4 * S), 0.5f)))

        private val speedInSecond = spec(
            listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)),
            listOf(SpeedRange(TimeRange(22 * S, 24 * S), 2f)),
        )

        private val speedInFirst = spec(
            listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)),
            listOf(SpeedRange(TimeRange(2 * S, 4 * S), 2f)),
        )

        private val twoSpeeds = spec(
            listOf(TimeRange(0, 10 * S), TimeRange(20 * S, 30 * S)),
            listOf(SpeedRange(TimeRange(S, 3 * S), 2f), SpeedRange(TimeRange(5 * S, 7 * S), 0.5f)),
        )

        private fun case(label: String, spec: EditSpec, sourceUs: Long, expectedOutputUs: Long?) =
            arrayOf<Any?>(label, spec, sourceUs, expectedOutputUs)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any?>> = listOf(
            case("two keeps: inside the first keep at 1x", twoKeeps, 5 * S, 5 * S),
            case("two keeps: inside the second keep adds the first keep length", twoKeeps, 25 * S, 15 * S),
            case("two keeps: first keep end is cut", twoKeeps, 10 * S, null),
            case("two keeps: second keep start is kept", twoKeeps, 20 * S, 10 * S),
            case("two keeps: one before the second keep start is cut", twoKeeps, 19_999_999, null),
            case("two keeps: last keep end is cut", twoKeeps, 30 * S, null),
            case("two keeps: middle of the gap is cut", twoKeeps, 15 * S, null),
            case("two keeps: before the first keep start is cut", twoKeeps, -1, null),
            case("two keeps: first keep start maps to zero", twoKeeps, 0, 0L),
            case("two keeps: one after the first keep start", twoKeeps, 1, 1L),
            case("two keeps: one before the first keep end", twoKeeps, 10 * S - 1, 10 * S - 1),
            case("two keeps: one after the first keep end is cut", twoKeeps, 10 * S + 1, null),
            case("two keeps: one after the second keep start", twoKeeps, 20 * S + 1, 10 * S + 1),
            case("two keeps: one before the second keep end", twoKeeps, 30 * S - 1, 20 * S - 1),
            case("two keeps: one after the last keep end is cut", twoKeeps, 30 * S + 1, null),
            case("2x part: inside it halves the elapsed part", fast, 3 * S, 2_500_000L),
            case("2x part: after it the part counts at half length", fast, 6 * S, 5 * S),
            case("2x part: one before its start", fast, 2 * S - 1, 2 * S - 1),
            case("2x part: its start", fast, 2 * S, 2 * S),
            case("2x part: one after its start floors the half microsecond", fast, 2 * S + 1, 2 * S),
            case("2x part: two after its start", fast, 2 * S + 2, 2 * S + 1),
            case("2x part: one before its end floors", fast, 4 * S - 1, 2_999_999L),
            case("2x part: its end", fast, 4 * S, 3 * S),
            case("2x part: one after its end", fast, 4 * S + 1, 3 * S + 1),
            case("2x part: one before the keep end", fast, 10 * S - 1, 9 * S - 1),
            case("0.5x part: its end counts the part at double length", slow, 4 * S, 6 * S),
            case("0.5x part: inside it doubles the elapsed part", slow, 3 * S, 4 * S),
            case("0.5x part: one after its start doubles", slow, 2 * S + 1, 2 * S + 2),
            case("0.5x part: one before its end", slow, 4 * S - 1, 6 * S - 2),
            case("2x in the second keep: after the part", speedInSecond, 25 * S, 14 * S),
            case("2x in the second keep: inside the part", speedInSecond, 23 * S, 12_500_000L),
            case("2x in the second keep: first keep is untouched", speedInSecond, 5 * S, 5 * S),
            case("2x in the first keep: later keep counts it at half length", speedInFirst, 22 * S, 11 * S),
            case("2x in the first keep: later keep start", speedInFirst, 20 * S, 9 * S),
            case("2x in the first keep: one before the later keep start is cut", speedInFirst, 20 * S - 1, null),
            case("2x in the first keep: one after the later keep start", speedInFirst, 20 * S + 1, 9 * S + 1),
            case("2x in the first keep: one before the later keep end", speedInFirst, 30 * S - 1, 19 * S - 1),
            case("2x and 0.5x parts: inside the 2x part", twoSpeeds, 2 * S, 1_500_000L),
            case("2x and 0.5x parts: between the parts", twoSpeeds, 4 * S, 3 * S),
            case("2x and 0.5x parts: inside the 0.5x part", twoSpeeds, 6 * S, 6 * S),
            case("2x and 0.5x parts: after both parts", twoSpeeds, 8 * S, 9 * S),
            case("2x and 0.5x parts: second keep adds both changed lengths", twoSpeeds, 25 * S, 16 * S),
        )
    }
}
