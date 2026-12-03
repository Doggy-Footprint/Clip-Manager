package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.feature.audioplayer.RepeatMode.ALL
import com.doggy.clip_manager.feature.audioplayer.RepeatMode.OFF
import com.doggy.clip_manager.feature.audioplayer.RepeatMode.ONE
import com.doggy.clip_manager.feature.audioplayer.TrackEnd.FIRST
import com.doggy.clip_manager.feature.audioplayer.TrackEnd.NEXT
import com.doggy.clip_manager.feature.audioplayer.TrackEnd.REPLAY
import com.doggy.clip_manager.feature.audioplayer.TrackEnd.RESHUFFLE
import com.doggy.clip_manager.feature.audioplayer.TrackEnd.STOP
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
internal class TrackEndTest(
    private val repeat: RepeatMode,
    private val shuffle: Boolean,
    private val hasNext: Boolean,
    private val expected: TrackEnd,
) {
    @Test
    fun trackEnd_followsTheTable() = assertEquals(expected, trackEnd(repeat, shuffle, hasNext))

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "repeat={0} shuffle={1} hasNext={2} -> {3}")
        fun table(): List<Array<Any>> = listOf(
            arrayOf(OFF, false, true, NEXT),
            arrayOf(OFF, false, false, STOP),
            arrayOf(OFF, true, true, NEXT),
            arrayOf(OFF, true, false, STOP),
            arrayOf(ALL, false, true, NEXT),
            arrayOf(ALL, false, false, FIRST),
            arrayOf(ALL, true, true, NEXT),
            arrayOf(ALL, true, false, RESHUFFLE),
            arrayOf(ONE, false, true, REPLAY),
            arrayOf(ONE, false, false, REPLAY),
            arrayOf(ONE, true, true, REPLAY),
            arrayOf(ONE, true, false, REPLAY),
        )
    }
}
