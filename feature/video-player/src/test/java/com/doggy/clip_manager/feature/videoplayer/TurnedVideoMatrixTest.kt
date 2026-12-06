package com.doggy.clip_manager.feature.videoplayer

import android.graphics.RectF
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TurnedVideoMatrixTest {
    private val portraitVideo = 1080f / 1920f
    private val landscapeVideo = 1920f / 1080f
    private val portraitPane = 1080 to 1700
    private val landscapePane = 1700 to 1080

    private fun bufferCornersOnView(degrees: Int, width: Int, height: Int): FloatArray {
        val w = width.toFloat()
        val h = height.toFloat()
        val corners = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        turnedVideoMatrix(degrees, width, height).mapPoints(corners)
        return corners.map { Math.round(it).toFloat() }.toFloatArray()
    }

    private fun viewIn(pane: Pair<Int, Int>, videoAspect: Float) =
        aspectFrame(AspectMode.FIT, videoAspect, pane.first, pane.second).let { it.width to it.height }

    private fun assertTurn(degrees: Int, view: Pair<Int, Int>, topLeft: Pair<Int, Int>, topRight: Pair<Int, Int>) {
        val (w, h) = view
        val corners = bufferCornersOnView(degrees, w, h)
        assertEquals("buffer top-left at $degrees", topLeft, corners[0].toInt() to corners[1].toInt())
        assertEquals("buffer top-right at $degrees", topRight, corners[2].toInt() to corners[3].toInt())
        val drawn = RectF(0f, 0f, w.toFloat(), h.toFloat())
        turnedVideoMatrix(degrees, w, h).mapRect(drawn)
        assertArrayEquals(
            "turned picture fills the view at $degrees",
            floatArrayOf(0f, 0f, w.toFloat(), h.toFloat()),
            floatArrayOf(drawn.left, drawn.top, drawn.right, drawn.bottom).map { Math.round(it).toFloat() }.toFloatArray(),
            0f,
        )
    }

    @Test
    fun noTurn_leavesTheBufferWhereItIs() {
        for (pane in listOf(portraitPane, landscapePane)) {
            val (w, h) = viewIn(pane, landscapeVideo)
            assertTurn(0, w to h, topLeft = 0 to 0, topRight = w to 0)
        }
    }

    @Test
    fun quarterTurn_putsTheBufferTopEdgeOnTheRightEdge() {
        for (pane in listOf(portraitPane, landscapePane)) {
            val (w, h) = viewIn(pane, portraitVideo)
            assertTurn(90, w to h, topLeft = w to 0, topRight = w to h)
        }
    }

    @Test
    fun halfTurn_putsTheBufferUpsideDown() {
        for (pane in listOf(portraitPane, landscapePane)) {
            val (w, h) = viewIn(pane, landscapeVideo)
            assertTurn(180, w to h, topLeft = w to h, topRight = 0 to h)
        }
    }

    @Test
    fun threeQuarterTurn_putsTheBufferTopEdgeOnTheLeftEdge() {
        for (pane in listOf(portraitPane, landscapePane)) {
            val (w, h) = viewIn(pane, portraitVideo)
            assertTurn(270, w to h, topLeft = 0 to h, topRight = 0 to 0)
        }
    }
}
