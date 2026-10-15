package com.doggy.clip_manager.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * V10 (F9, C11-C13) state transitions and V11 (F10, C14) tap judgement.
 * States are reached only through the public API; positions are chosen so that LIFO order,
 * which stack receives "current", and eviction of the oldest are each distinguishable.
 */
class SeekHistoryTest {

    private fun flags(h: SeekHistory) = h.canBack to h.canForward

    // ---- S-empty ----

    @Test
    fun sEmpty_C13_initialFlagsFalse() {
        assertEquals(false to false, flags(SeekHistory()))
    }

    @Test
    fun sEmpty_C13_backReturnsNullAndDoesNotPushCurrent() {
        val h = SeekHistory()
        assertNull(h.back(99))
        assertEquals(false to false, flags(h))
    }

    @Test
    fun sEmpty_C13_forwardReturnsNullAndDoesNotPushCurrent() {
        val h = SeekHistory()
        assertNull(h.forward(99))
        assertEquals(false to false, flags(h))
    }

    @Test
    fun sEmpty_record_movesToBackOnly() {
        val h = SeekHistory()
        h.record(10)
        assertEquals(true to false, flags(h))
        assertEquals(10L, h.back(50))
    }

    // ---- S-back-only ----

    @Test
    fun sBackOnly_recordAddsSecondEntryLifo() {
        val h = SeekHistory().apply { record(1); record(2) }
        h.record(3)
        assertEquals(true to false, flags(h))
        assertEquals(3L, h.back(100))
        assertEquals(2L, h.back(101))
        assertEquals(1L, h.back(102))
        assertNull(h.back(103))
    }

    @Test
    fun sBackOnly_backMovesToBothAndPushesCurrentOntoForward() {
        val h = SeekHistory().apply { record(1); record(2) }
        assertEquals(2L, h.back(10))
        assertEquals(true to true, flags(h))
        assertEquals(10L, h.forward(2))
    }

    @Test
    fun sBackOnly_singleEntryBackLeavesForwardOnly() {
        val h = SeekHistory().apply { record(1) }
        assertEquals(1L, h.back(10))
        assertEquals(false to true, flags(h))
    }

    @Test
    fun sBackOnly_forwardReturnsNullAndKeepsState() {
        val h = SeekHistory().apply { record(1); record(2) }
        assertNull(h.forward(77))
        assertEquals(true to false, flags(h))
        assertEquals(2L, h.back(5))
        assertEquals(1L, h.back(6))
    }

    // ---- S-both ----

    private fun both() = SeekHistory().apply { record(1); record(2); back(10) } // back=[1], forward=[10]

    @Test
    fun sBoth_C12_recordClearsForwardAndPushesBack() {
        val h = both()
        h.record(3)
        assertEquals(true to false, flags(h))
        assertNull(h.forward(0))
        assertEquals(3L, h.back(50))
        assertEquals(1L, h.back(51))
        assertNull(h.back(52))
    }

    @Test
    fun sBoth_backStacksCurrentOnForwardLifo() {
        val h = both()
        assertEquals(1L, h.back(20))
        assertEquals(false to true, flags(h))
        assertEquals(20L, h.forward(30))
        assertEquals(10L, h.forward(31))
        assertNull(h.forward(32))
    }

    @Test
    fun sBoth_C12_forwardReturnsToOriginalPositionAndPushesCurrentOntoBack() {
        val h = both()
        assertEquals(10L, h.forward(20))
        assertEquals(true to false, flags(h))
        assertEquals(20L, h.back(0))
        assertEquals(1L, h.back(1))
    }

    @Test
    fun record_back_forward_C12_roundTripReturnsOriginalPosition() {
        val h = SeekHistory()
        h.record(1_000)
        assertEquals(1_000L, h.back(5_000))
        assertEquals(5_000L, h.forward(1_000))
        assertEquals(true to false, flags(h))
    }

    // ---- S-full ----

    private fun full() = SeekHistory().apply { (1L..5L).forEach { record(it) } }

    @Test
    fun sFull_C11_sixthRecordEvictsOldestKeepingFive() {
        val h = full()
        h.record(6)
        val popped = generateSequence { h.back(100) }.toList()
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), popped)
        assertFalse(h.canBack)
    }

    @Test
    fun sFull_backPopsNewestAndEnablesForward() {
        val h = full()
        assertEquals(5L, h.back(100))
        assertEquals(true to true, flags(h))
    }

    @Test
    fun sFull_forwardReturnsNullAndKeepsState() {
        val h = full()
        assertNull(h.forward(100))
        assertEquals(true to false, flags(h))
        assertEquals(5L, h.back(100))
    }

    @Test
    fun sFull_C11_fiveBacksFillForwardStackWithEachCurrent() {
        val h = full()
        val popped = (1..5).map { h.back(100L + it) }
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), popped)
        assertEquals(false to true, flags(h))
        val forwarded = generateSequence { h.forward(0) }.toList()
        assertEquals(listOf(105L, 104L, 103L, 102L, 101L), forwarded)
    }

    // ---- V11: isTapSeek ----

    @Test
    fun isTapSeek_C14_zeroChangesIsNotTap() = assertFalse(isTapSeek(0))

    @Test
    fun isTapSeek_C14_oneChangeIsTap() = assertTrue(isTapSeek(1))

    @Test
    fun isTapSeek_C14_twoChangesIsDrag() = assertFalse(isTapSeek(2))
}
