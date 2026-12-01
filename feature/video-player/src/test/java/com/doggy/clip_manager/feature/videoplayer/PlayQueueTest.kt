package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.extension.OpenRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayQueueTest {
    private val a = video("a.mp4")
    private val b = video("b.mp4")
    private val c = video("c.mp4")
    private val picture = OpenRequest.Image("content://pictures/1")

    @Test
    fun middleOfQueue_hasBothNeighbors() {
        val queue = PlayQueue(navigatorShowing(b, a, b, c), b)

        assertTrue(queue.has(-1))
        assertTrue(queue.has(1))
    }

    @Test
    fun firstOfQueue_hasNoPrevious() {
        val queue = PlayQueue(navigatorShowing(a, a, b, c), a)

        assertFalse(queue.has(-1))
        assertTrue(queue.has(1))
    }

    @Test
    fun lastOfQueue_hasNoNext() {
        val queue = PlayQueue(navigatorShowing(c, a, b, c), c)

        assertTrue(queue.has(-1))
        assertFalse(queue.has(1))
    }

    @Test
    fun openedWithoutQueue_hasNoNeighbors() {
        val queue = PlayQueue(navigatorShowing(a), a)

        assertFalse(queue.has(-1))
        assertFalse(queue.has(1))
    }

    @Test
    fun next_opensFollowingVideoAndSkipsOtherKinds() {
        val navigator = navigatorShowing(a, a, picture, b)

        PlayQueue(navigator, a).move(1)

        assertEquals(b.path, navigator.openState.video)
    }

    @Test
    fun previous_opensPrecedingVideo() {
        val navigator = navigatorShowing(c, a, b, c)

        PlayQueue(navigator, c).move(-1)

        assertEquals(b.path, navigator.openState.video)
    }

    @Test
    fun moveToFirst_fromLast_opensFirstVideo() {
        val navigator = navigatorShowing(c, a, picture, b, c)

        val moved = PlayQueue(navigator, c).moveToFirst()

        assertTrue(moved)
        assertEquals(a.path, navigator.openState.video)
    }

    @Test
    fun moveToFirst_onFirstOrWithoutQueue_reportsNothingToMoveTo() {
        val first = navigatorShowing(a, a, b)
        val alone = navigatorShowing(b)

        assertFalse(PlayQueue(first, a).moveToFirst())
        assertFalse(PlayQueue(alone, b).moveToFirst())
        assertEquals(a.path, first.openState.video)
        assertEquals(b.path, alone.openState.video)
    }

    @Test
    fun staleQueue_afterTheSlotMovedOn_doesNotSkipTwice() {
        val navigator = navigatorShowing(a, a, b, c)
        val shownFirst = PlayQueue(navigator, a)

        shownFirst.move(1)
        shownFirst.move(1)

        assertEquals(b.path, navigator.openState.video)
        assertFalse(shownFirst.has(1))
    }
}
