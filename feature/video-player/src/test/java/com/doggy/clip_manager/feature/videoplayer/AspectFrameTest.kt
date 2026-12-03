package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.ui.unit.IntRect
import org.junit.Assert.assertEquals
import org.junit.Test

class AspectFrameTest {
    private val wide = 16f / 9f

    private fun frame(mode: AspectMode, videoAspect: Float?, width: Int = 1280, height: Int = 800) =
        aspectFrame(mode, videoAspect, width, height)

    @Test
    fun fit_letterboxesAWideVideoOnATallerSurface() {
        assertEquals(IntRect(0, 40, 1280, 760), frame(AspectMode.FIT, wide))
    }

    @Test
    fun fit_pillarboxesANarrowVideo() {
        assertEquals(IntRect(374, 0, 907, 800), frame(AspectMode.FIT, 2f / 3f))
    }

    @Test
    fun fill_coversTheSurfaceAndCropsTheOverflow() {
        assertEquals(IntRect(-71, 0, 1351, 800), frame(AspectMode.FILL, wide))
        assertEquals(IntRect(0, -560, 1280, 1360), frame(AspectMode.FILL, 2f / 3f))
    }

    @Test
    fun stretch_alwaysTakesTheWholeSurface() {
        assertEquals(IntRect(0, 0, 1280, 800), frame(AspectMode.STRETCH, wide))
        assertEquals(IntRect(0, 0, 1280, 800), frame(AspectMode.STRETCH, null))
    }

    @Test
    fun forcedRatios_ignoreTheVideoAndFitInsideTheSurface() {
        assertEquals(IntRect(0, 40, 1280, 760), frame(AspectMode.RATIO_16_9, 1f))
        assertEquals(IntRect(107, 0, 1174, 800), frame(AspectMode.RATIO_4_3, wide))
        assertEquals(IntRect(0, 555, 1080, 1365), frame(AspectMode.RATIO_4_3, wide, width = 1080, height = 1920))
    }

    @Test
    fun unknownVideoAspect_fitsAndFillsTheWholeSurface() {
        assertEquals(IntRect(0, 0, 1280, 800), frame(AspectMode.FIT, null))
        assertEquals(IntRect(0, 0, 1280, 800), frame(AspectMode.FILL, 0f))
    }

    @Test
    fun matchingRatio_fitAndFillAgree() {
        assertEquals(IntRect(0, 0, 1600, 900), frame(AspectMode.FIT, wide, 1600, 900))
        assertEquals(IntRect(0, 0, 1600, 900), frame(AspectMode.FILL, wide, 1600, 900))
    }

    @Test
    fun emptySurface_isReturnedAsIs() {
        assertEquals(IntRect(0, 0, 0, 0), frame(AspectMode.FILL, wide, 0, 0))
    }
}
