package com.doggy.clip_manager.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomFrameTest {

    private val frame = ZoomFrame(viewport = Size(1000f, 800f), content = Size(6000f, 4000f), maxScale = 5f)

    private fun screenOf(contentPoint: Offset, transform: ZoomTransform): Offset {
        val fitted = Size(1000f, 1000f * 4000f / 6000f)
        val layout = Offset((1000f - fitted.width) / 2f + contentPoint.x * fitted.width, (800f - fitted.height) / 2f + contentPoint.y * fitted.height)
        val center = Offset(500f, 400f)
        return center + (layout - center) * transform.scale + transform.offset
    }

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals("x of $actual", expected.x, actual.x, TOLERANCE)
        assertEquals("y of $actual", expected.y, actual.y, TOLERANCE)
    }

    @Test
    fun fitted_letterboxesTheContentInsideTheViewport() {
        assertEquals(1000f, frame.fitted.width, TOLERANCE)
        assertEquals(666.67f, frame.fitted.height, TOLERANCE)
    }

    @Test
    fun clamp_keepsTheScaleBetweenFitAndMax() {
        assertEquals(1f, frame.clamp(ZoomTransform(0.4f, Offset.Zero)).scale)
        assertEquals(5f, frame.clamp(ZoomTransform(9f, Offset.Zero)).scale)
    }

    @Test
    fun clamp_neverPullsAContentEdgeInsideTheViewport() {
        val clamped = frame.clamp(ZoomTransform(2f, Offset(900f, -900f)))

        assertEquals(0f, screenOf(Offset(0f, 0f), clamped).x, TOLERANCE)
        assertEquals(800f, screenOf(Offset(1f, 1f), clamped).y, TOLERANCE)
    }

    @Test
    fun clamp_centersAnAxisThatStillFitsInsideTheViewport() {
        val clamped = frame.clamp(ZoomTransform(1.1f, Offset(0f, 50f)))

        assertEquals(0f, clamped.offset.y, TOLERANCE)
    }

    @Test
    fun gesture_keepsTheContentUnderTheFingersInPlace() {
        val centroid = screenOf(Offset(0.7f, 0.5f), ZoomTransform.Identity)

        val zoomed = frame.gesture(ZoomTransform.Identity, centroid, Offset.Zero, 2f)

        assertEquals(2f, zoomed.scale)
        assertNear(centroid, screenOf(Offset(0.7f, 0.5f), zoomed))
    }

    @Test
    fun gesture_panMovesTheContentWithTheFingers() {
        val zoomed = ZoomTransform(3f, Offset.Zero)

        val panned = frame.gesture(zoomed, Offset(500f, 400f), Offset(-120f, 30f), 1f)

        assertNear(Offset(-120f, 30f), panned.offset)
    }

    @Test
    fun doubleTap_zoomsInAroundTheTap_andAgainReturnsToFit() {
        val tap = screenOf(Offset(0.6f, 0.4f), ZoomTransform.Identity)

        val zoomed = frame.doubleTap(ZoomTransform.Identity, tap, 2.5f)

        assertEquals(2.5f, zoomed.scale)
        assertNear(tap, screenOf(Offset(0.6f, 0.4f), zoomed))
        assertEquals(ZoomTransform.Identity, frame.doubleTap(zoomed, tap, 2.5f))
    }

    @Test
    fun doubleTap_nearACornerStopsAtTheContentEdge() {
        val zoomed = frame.doubleTap(ZoomTransform.Identity, Offset(0f, 0f), 2.5f)

        assertNear(Offset(0f, 0f), screenOf(Offset(0f, 0f), zoomed))
    }

    @Test
    fun consumesDrag_neverAtFitSoTheParentPages() {
        assertFalse(frame.consumesDrag(ZoomTransform.Identity, Offset(-40f, 0f)))
        assertFalse(frame.consumesDrag(ZoomTransform.Identity, Offset(40f, 0f)))
    }

    @Test
    fun consumesDrag_whileZoomedUntilThatEdgeIsReached() {
        val centered = ZoomTransform(2f, Offset.Zero)
        val rightEdgeShown = frame.clamp(ZoomTransform(2f, Offset(-10_000f, 0f)))

        assertTrue(frame.consumesDrag(centered, Offset(-40f, 0f)))
        assertTrue(frame.consumesDrag(centered, Offset(40f, 0f)))
        assertFalse(frame.consumesDrag(rightEdgeShown, Offset(-40f, 0f)))
        assertTrue(frame.consumesDrag(rightEdgeShown, Offset(40f, 0f)))
        assertTrue(frame.consumesDrag(rightEdgeShown, Offset(-5f, 40f)))
    }

    @Test
    fun visibleContent_isTheWholeContentAtFit() {
        assertEquals(Rect(0f, 0f, 1f, 1f), frame.visibleContent(ZoomTransform.Identity))
    }

    @Test
    fun visibleContent_isTheShownPartOfTheContentWhenZoomed() {
        val visible = frame.visibleContent(ZoomTransform(4f, Offset.Zero))

        assertEquals(0.375f, visible.left, TOLERANCE)
        assertEquals(0.625f, visible.right, TOLERANCE)
        assertEquals(0.35f, visible.top, TOLERANCE)
        assertEquals(0.65f, visible.bottom, TOLERANCE)
    }

    @Test
    fun maxScale_ofAnImageBiggerThanTheScreen_showsEachImagePixelAsTwoScreenPixels() {
        val longCapture = ZoomFrame(viewport = Size(1080f, 970f), content = Size(1080f, 12000f))

        assertEquals(2f * 1080f, longCapture.fitted.width * longCapture.maxScale, 1f)
    }

    @Test
    fun maxScale_ofAnImageSmallerThanTheScreen_staysFiveTimesTheFit() {
        val icon = ZoomFrame(viewport = Size(1080f, 970f), content = Size(200f, 100f))

        assertEquals(5f, icon.maxScale)
    }

    @Test
    fun emptyContent_actsAsAViewportSizedContent() {
        val unknown = ZoomFrame(viewport = Size(1000f, 800f), content = Size.Zero, maxScale = 5f)

        assertEquals(Size(1000f, 800f), unknown.fitted)
    }

    private companion object {
        const val TOLERANCE = 0.01f
    }
}
