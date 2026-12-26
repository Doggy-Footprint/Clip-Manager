package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AbRepeatTest {
    @Test
    fun markingAThenB_makesARange() {
        assertEquals(AbRepeat.Range(2_000, 5_000), AbRepeat.Unmarked.markA(2_000).markB(5_000))
    }

    @Test
    fun movingAInsideTheRange_keepsB() {
        assertEquals(AbRepeat.Range(4_999, 5_000), AbRepeat.Range(2_000, 5_000).markA(4_999))
        assertEquals(AbRepeat.Range(0, 5_000), AbRepeat.Range(2_000, 5_000).markA(0))
    }

    @Test
    fun movingAOntoOrPastB_clearsB() {
        assertEquals(AbRepeat.From(5_000), AbRepeat.Range(2_000, 5_000).markA(5_000))
        assertEquals(AbRepeat.From(9_000), AbRepeat.Range(2_000, 5_000).markA(9_000))
    }

    @Test
    fun bBeforeOrOnA_isRefused() {
        assertEquals(AbRepeat.From(2_000), AbRepeat.From(2_000).markB(2_000))
        assertEquals(AbRepeat.Range(2_000, 5_000), AbRepeat.Range(2_000, 5_000).markB(1_000))
        assertFalse(AbRepeat.From(2_000).canMarkB(2_000))
        assertTrue(AbRepeat.From(2_000).canMarkB(2_001))
        assertFalse(AbRepeat.Unmarked.canMarkB(2_001))
    }

    @Test
    fun aBackwardsRange_cannotExist() {
        assertThrows(IllegalArgumentException::class.java) { AbRepeat.Range(5_000, 5_000) }
    }
}
