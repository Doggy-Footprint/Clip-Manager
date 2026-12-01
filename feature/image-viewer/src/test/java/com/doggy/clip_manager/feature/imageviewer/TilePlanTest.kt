package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.doggy.clip_manager.core.ui.ZoomFrame
import com.doggy.clip_manager.core.ui.ZoomTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePlanTest {

    private val huge = ImageBounds(6000, 4000, "image/jpeg")
    private val baseSample = fitSample(huge.width, huge.height)

    private fun planAt(viewport: IntSize, scale: Float, offset: Offset = Offset.Zero, orientation: Orientation = Orientation.NORMAL): TilePlan? {
        val frame = ZoomFrame(Size(viewport.width.toFloat(), viewport.height.toFloat()), orientation.displayed(huge.size), maxScale = 5f)
        val visible = frame.visibleContent(frame.clamp(ZoomTransform(scale, offset)))
        return planTile(huge, orientation, visible, viewport, baseSample)
    }

    @Test
    fun atFit_theFitDecodeIsSharpEnough() {
        assertEquals(4, baseSample)
        assertNull(planAt(IntSize(1280, 800), 1f))
    }

    @Test
    fun zoomedIn_decodesOnlyTheVisibleRegion_atScreenResolution() {
        val plan = planAt(IntSize(1280, 800), 4f)

        requireNotNull(plan)
        assertEquals(1, plan.sample)
        assertEquals(1600f, plan.region.width.toFloat(), 2f)
        assertEquals(1000f, plan.region.height.toFloat(), 2f)
        assertEquals(2200f, plan.region.left.toFloat(), 1f)
        assertEquals(1500f, plan.region.top.toFloat(), 1f)
    }

    @Test
    fun rotatedPhoto_pannedToItsTop_decodesTheStoredLeftEdge_atScreenResolution() {
        val plan = planAt(IntSize(800, 1280), 4f, Offset(0f, 1e5f), Orientation.ROTATED_90)

        requireNotNull(plan)
        assertEquals(1, plan.sample)
        assertEquals(0, plan.region.left)
        assertEquals(1600f, plan.region.width.toFloat(), 2f)
        assertEquals(1500f, plan.region.top.toFloat(), 1f)
        assertEquals(1000f, plan.region.height.toFloat(), 2f)
    }

    @Test
    fun anyZoomPanAndOrientation_keepsTheTileWithinTwiceTheViewport_andNeverDecodesTheWholeImageAtFullSize() {
        val viewports = listOf(IntSize(1280, 800), IntSize(800, 1280), IntSize(1080, 2400), IntSize(2560, 1600), IntSize(3840, 2160))
        val offsets = listOf(Offset.Zero, Offset(1e5f, 1e5f), Offset(-1e5f, 0f))
        for (viewport in viewports) {
            for (orientation in Orientation.entries) {
                for (step in 0..40) {
                    val scale = 1f + step * 0.1f
                    for (offset in offsets) {
                        val plan = planAt(viewport, scale, offset, orientation) ?: continue
                        val tile = IntSize(plan.region.width / plan.sample, plan.region.height / plan.sample)
                        val shown = orientation.displayed(tile)
                        val label = "$orientation $viewport x$scale $plan"
                        assertTrue(label, shown.width <= 2 * viewport.width && shown.height <= 2 * viewport.height)
                        assertTrue(label, tile.width <= 4096 && tile.height <= 4096)
                    }
                }
            }
        }
    }
}
