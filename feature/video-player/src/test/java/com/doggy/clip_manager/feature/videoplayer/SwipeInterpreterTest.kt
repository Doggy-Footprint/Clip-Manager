package com.doggy.clip_manager.feature.videoplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwipeInterpreterTest {
    private val width = 1000f
    private val height = 500f
    private val slop = 10f

    private fun interpreter(startX: Float) = SwipeInterpreter(startX, width, height, slop)

    @Test
    fun movementWithinTouchSlop_staysUndecided() {
        val swipe = interpreter(startX = 100f)

        assertNull(swipe.drag(6f, 6f))
        assertNull(swipe.drag(0f, -10f))
    }

    @Test
    fun horizontalDrag_scrubsByPaneWidthFractionMeasuredFromTheLockPoint() {
        val swipe = interpreter(startX = 100f)

        assertEquals(SwipeIntent.Scrub(0), swipe.drag(20f, 5f))
        assertEquals(SwipeIntent.Scrub(SCRUB_MS_PER_PANE_WIDTH / 10), swipe.drag(120f, 5f))
        assertEquals(SwipeIntent.Scrub(-SCRUB_MS_PER_PANE_WIDTH / 10), swipe.drag(-80f, 5f))
    }

    @Test
    fun verticalDragOnLeftHalf_changesBrightnessUpIsPositive() {
        val swipe = interpreter(startX = 499f)

        assertEquals(SwipeIntent.Brightness(0f), swipe.drag(0f, -20f))
        assertEquals(SwipeIntent.Brightness(0.5f), swipe.drag(0f, -270f))
        assertEquals(SwipeIntent.Brightness(-0.2f), swipe.drag(0f, 80f))
    }

    @Test
    fun verticalDragOnRightHalf_changesVolume() {
        val swipe = interpreter(startX = 500f)

        assertEquals(SwipeIntent.Volume(0f), swipe.drag(0f, 20f))
        assertEquals(SwipeIntent.Volume(-0.5f), swipe.drag(0f, 270f))
    }

    @Test
    fun lockedAxis_isKeptWhenTheFingerTurns() {
        val horizontal = interpreter(startX = 100f)
        horizontal.drag(20f, 0f)
        assertEquals(SwipeIntent.Scrub(0), horizontal.drag(20f, 400f))

        val vertical = interpreter(startX = 900f)
        vertical.drag(0f, -20f)
        assertEquals(SwipeIntent.Volume(0f), vertical.drag(600f, -20f))
    }

    @Test
    fun diagonalAtTheSlop_picksTheLargerComponent() {
        assertEquals(SwipeIntent.Scrub(0), interpreter(startX = 900f).drag(9f, -8f))
        assertEquals(SwipeIntent.Volume(0f), interpreter(startX = 900f).drag(8f, -9f))
        assertEquals(SwipeIntent.Volume(0f), interpreter(startX = 900f).drag(8f, -8f))
    }

    @Test
    fun emptyPane_neverLocks() {
        assertNull(SwipeInterpreter(0f, 0f, 0f, slop).drag(100f, 0f))
    }
}
