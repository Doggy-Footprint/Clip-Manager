package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ZoomTest {
    private val viewport = Size(800f, 1200f)

    private fun contentAt(zoom: Zoom, screen: Offset) = (screen - zoom.offset) / zoom.scale

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }

    @Test
    fun zoomingKeepsTheContentUnderTheFingersInPlace() {
        val focus = Offset(300f, 500f)
        val once = Zoom().zoomedAt(focus, 2f, viewport)
        assertEquals(2f, once.scale)
        assertNear(contentAt(Zoom(), focus), contentAt(once, focus))
        val twice = once.zoomedAt(Offset(100f, 900f), 1.5f, viewport)
        assertNear(contentAt(once, Offset(100f, 900f)), contentAt(twice, Offset(100f, 900f)))
    }

    @Test
    fun scaleStaysBetweenOneAndFour() {
        assertEquals(MAX_ZOOM, Zoom().zoomedAt(Offset(10f, 10f), 10f, viewport).scale)
        val out = Zoom(2f, Offset(-200f, -300f)).zoomedAt(Offset(10f, 10f), 0.1f, viewport)
        assertEquals(Zoom(MIN_ZOOM, Offset.Zero), out)
    }

    @Test
    fun panningStopsAtTheEdgesOfTheZoomedContent() {
        val zoom = Zoom(2f, Offset.Zero)
        assertEquals(Offset.Zero, zoom.translatedBy(Offset(50f, 50f), viewport).offset)
        assertEquals(Offset(-800f, -1200f), zoom.translatedBy(Offset(-5000f, -5000f), viewport).offset)
        assertEquals(Offset.Zero, Zoom().translatedBy(Offset(-40f, -40f), viewport).offset)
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
