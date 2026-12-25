package com.doggy.clip_manager.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VotesTest {

    @Test
    fun score_isLikesMinusDislikes() {
        assertEquals(-3, Votes(likes = 4, dislikes = 7).score)
    }

    @Test
    fun steps_areOneAndTenInBothDirections() {
        assertEquals(setOf(1, 10, -1, -10), VoteStep.entries.map { it.delta }.toSet())
    }
}
