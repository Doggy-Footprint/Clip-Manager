package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.extension.OpenRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlayQueueTest {
    private val a = video("a.mp4")
    private val b = video("b.mp4")
    private val c = video("c.mp4")
    private val picture = OpenRequest.Image("content://pictures/1")

    @Test
    fun theQueue_holdsTheVideosOfTheSlotInOrder_andSkipsOtherKinds() {
        assertEquals(listOf(a, b, c), playQueue(navigatorShowing(b, a, picture, b, c), b).requests)
    }

    @Test
    fun aVideoOpenedWithoutAQueue_isAloneInIt() {
        assertEquals(listOf(a), playQueue(navigatorShowing(a), a).requests)
        assertEquals(listOf(a), playQueue(navigatorShowing(a, b, c), a).requests)
    }

    @Test
    fun aVideoTheSlotDoesNotShow_isAloneInItsQueue() {
        assertEquals(listOf(c), playQueue(navigatorShowing(a, a, b, c), c).requests)
    }

    @Test
    fun open_showsTheVideoAndHandsOverTheQueue() {
        val navigator = navigatorShowing(a, a, b, c)

        val moved = playQueue(navigator, a).open(c, listOf(c, b, a))

        assertEquals(c.path, navigator.openState.video)
        assertEquals(listOf(c, b, a), navigator.openState.videoSlot?.queue)
        assertEquals(playQueue(navigator, c), moved)
    }

    @Test
    fun aStaleQueue_afterTheSlotMovedOn_doesNotSkipTwice() {
        val navigator = navigatorShowing(a, a, b, c)
        val shownFirst = playQueue(navigator, a)

        assertNotNull(shownFirst.open(b, shownFirst.requests))
        assertNull(shownFirst.open(c, shownFirst.requests))

        assertEquals(b.path, navigator.openState.video)
    }
}
