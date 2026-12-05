package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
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
}
