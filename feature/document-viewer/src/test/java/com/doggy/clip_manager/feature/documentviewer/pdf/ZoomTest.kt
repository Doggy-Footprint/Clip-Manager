package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZoomTest {
    private val viewport = Size(800f, 1200f)
    private val frame = ZoomFrame(viewport, minScale = FIT_WIDTH_ZOOM)

    private fun Zoom.zoomedAt(focus: Offset, factor: Float, frame: ZoomFrame) = scaledAt(focus, factor, frame).clampedTo(frame)

    private fun contentAt(zoom: Zoom, screen: Offset) = (screen - zoom.offset) / zoom.scale

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }

    @Test
    fun zoomingKeepsTheContentUnderTheFingersInPlace() {
        val focus = Offset(300f, 500f)
        val once = Zoom().zoomedAt(focus, 2f, frame)
        assertEquals(2f, once.scale)
        assertNear(contentAt(Zoom(), focus), contentAt(once, focus))
        val twice = once.zoomedAt(Offset(100f, 900f), 1.5f, frame)
        assertNear(contentAt(once, Offset(100f, 900f)), contentAt(twice, Offset(100f, 900f)))
    }

    @Test
    fun scaleStaysBetweenTheFrameMinimumAndFour() {
        assertEquals(MAX_ZOOM, Zoom().zoomedAt(Offset(10f, 10f), 10f, frame).scale)
        val out = Zoom(2f, Offset(-200f, -300f)).zoomedAt(Offset(10f, 10f), 0.1f, frame)
        assertEquals(Zoom(FIT_WIDTH_ZOOM, Offset.Zero), out)
    }

    @Test
    fun fitPageScale_fitsThePageHeightButNeverGoesAboveFitWidth() {
        assertEquals(0.5f, fitPageScale(viewportHeight = 600f, pageHeight = 1200f))
        assertEquals(FIT_WIDTH_ZOOM, fitPageScale(viewportHeight = 1200f, pageHeight = 600f))
    }

    @Test
    fun belowFitWidth_theContentIsCentredAcrossAndHeldAtTheTop() {
        val wide = ZoomFrame(viewport, minScale = 0.5f)
        assertEquals(Zoom(0.5f, Offset(200f, 0f)), Zoom().zoomedAt(Offset(400f, 600f), 0.1f, wide))
        assertEquals(Zoom(0.5f, Offset(200f, 0f)), Zoom(0.5f, Offset(200f, 0f)).translatedBy(Offset(-300f, -300f), wide))
    }

    @Test
    fun aFrameThatNoLongerAllowsTheScale_raisesItToTheNewMinimum() {
        assertEquals(Zoom(FIT_WIDTH_ZOOM, Offset.Zero), Zoom(0.5f, Offset(200f, 0f)).clampedTo(frame))
    }

    @Test
    fun panningStopsAtTheEdgesOfTheZoomedContent() {
        val zoom = Zoom(2f, Offset.Zero)
        assertEquals(Offset.Zero, zoom.translatedBy(Offset(50f, 50f), frame).offset)
        assertEquals(Offset(-800f, -1200f), zoom.translatedBy(Offset(-5000f, -5000f), frame).offset)
        assertEquals(Offset.Zero, Zoom().translatedBy(Offset(-40f, -40f), frame).offset)
    }

    @Test
    fun visibleRegion_isTheWholePageWhenItFitsOnScreen() {
        assertEquals(PageRegion.FULL, visibleRegion(Rect(8f, 8f, 792f, 1000f), Zoom(), viewport))
    }

    @Test
    fun visibleRegion_isThePartOfThePageOnScreenWhenZoomed() {
        val page = Rect(0f, 0f, 800f, 1200f)
        val region = visibleRegion(page, Zoom(2f, Offset(-400f, -600f)), viewport)
        assertEquals(PageRegion(0.25f, 0.25f, 0.75f, 0.75f), region)
    }

    @Test
    fun visibleRegion_isNullForAPageOffScreen() {
        assertNull(visibleRegion(Rect(0f, 1300f, 800f, 2400f), Zoom(), viewport))
    }

    @Test
    fun contentWindow_followsZoomAndPan() {
        val zoom = Zoom(2f, Offset(0f, -600f))
        assertEquals(300f, zoom.toContentY(0f))
        assertEquals(900f, zoom.toContentY(viewport.height))
    }
}
