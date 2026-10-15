package com.doggy.clip_manager.feature.mainlayer

import com.doggy.clip_manager.core.player.SeekHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** V17 (F10): state transitions of SeekGestureRecorder observed through a real SeekHistory. */
class SeekGestureRecorderTest {
    private val history = SeekHistory()
    private val recorder = SeekGestureRecorder(history)

    private fun gesture(before: Long, changes: Int) {
        recorder.onGestureStart(before)
        repeat(changes) { recorder.onChange() }
        recorder.onFinished()
    }

    @Test
    fun tap_oneChange_recordsPositionBeforeSeek() {
        gesture(1_000, 1)
        assertTrue(history.canBack)
        assertEquals(1_000L, history.back(9_000))
        assertNull(history.back(9_001))
    }

    @Test
    fun drag_twoChanges_recordsNothing() {
        gesture(1_000, 2)
        assertFalse(history.canBack)
    }

    @Test
    fun drag_manyChanges_recordsNothing() {
        gesture(1_000, 7)
        assertFalse(history.canBack)
    }

    @Test
    fun zeroChanges_recordsNothing() {
        gesture(1_000, 0)
        assertFalse(history.canBack)
    }

    @Test
    fun consecutiveGestures_dragThenTap_countResetsSoTapIsRecorded() {
        gesture(1_000, 3)
        gesture(3_000, 1)
        assertEquals(3_000L, history.back(0))
        assertNull(history.back(1))
    }

    @Test
    fun consecutiveGestures_tapThenDrag_dragNotRecorded() {
        gesture(1_000, 1)
        gesture(2_000, 2)
        assertEquals(1_000L, history.back(0))
        assertNull(history.back(1))
    }

    @Test
    fun consecutiveGestures_tapThenTap_bothRecordedInOrder() {
        gesture(1_000, 1)
        gesture(2_000, 1)
        assertEquals(2_000L, history.back(0))
        assertEquals(1_000L, history.back(1))
    }

    @Test
    fun consecutiveGestures_zeroThenTap_countDoesNotLeak() {
        gesture(1_000, 0)
        gesture(2_000, 1)
        assertEquals(2_000L, history.back(0))
        assertNull(history.back(1))
    }

    @Test
    fun tap_clearsForwardStackViaRecord() {
        history.record(500)
        history.back(800)
        assertTrue(history.canForward)
        gesture(1_000, 1)
        assertFalse(history.canForward)
    }
}
