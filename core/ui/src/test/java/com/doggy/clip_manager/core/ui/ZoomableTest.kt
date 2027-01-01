package com.doggy.clip_manager.core.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ZoomableTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val landscape = Size(300f, 200f)

    private fun showPager(zooms: List<ZoomState>): PagerState {
        lateinit var pager: PagerState
        composeTestRule.setContent {
            pager = rememberPagerState { zooms.size }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                Box(Modifier.fillMaxSize().zoomable(zooms[page]).testTag("page$page"))
            }
        }
        composeTestRule.waitForIdle()
        return pager
    }

    @Test
    fun doubleTap_zoomsIn_andDoubleTapAgainReturnsToFit() {
        val zoom = ZoomState(landscape)
        composeTestRule.setContent { Box(Modifier.fillMaxSize().zoomable(zoom).testTag("zoom")) }

        composeTestRule.onNodeWithTag("zoom").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()
        assertEquals(zoom.doubleTapScale, zoom.transform.scale, 0.001f)

        composeTestRule.onNodeWithTag("zoom").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()
        assertEquals(ZoomTransform.Identity, zoom.transform)
    }

    @Test
    fun twoQuickSwipes_atFit_doNotZoom() {
        val zoom = ZoomState(landscape)
        composeTestRule.setContent { Box(Modifier.fillMaxSize().zoomable(zoom).testTag("zoom")) }

        composeTestRule.onNodeWithTag("zoom").performTouchInput {
            swipeDown(startY = height * 0.25f, endY = height * 0.75f, durationMillis = 80)
            advanceEventTime(50)
            swipeDown(startY = height * 0.25f, endY = height * 0.75f, durationMillis = 80)
        }
        composeTestRule.waitForIdle()

        assertEquals(ZoomTransform.Identity, zoom.transform)
    }

    @Test
    fun pinch_zoomsAroundTheFingers_upToTheMaximum() {
        val zoom = ZoomState(landscape)
        composeTestRule.setContent { Box(Modifier.fillMaxSize().zoomable(zoom).testTag("zoom")) }

        composeTestRule.onNodeWithTag("zoom").performTouchInput {
            pinch(center - Offset(10f, 0f), center - Offset(150f, 0f), center + Offset(10f, 0f), center + Offset(150f, 0f))
        }
        composeTestRule.waitForIdle()

        assertEquals(zoom.maxScale, zoom.transform.scale, 0.001f)
    }

    @Test
    fun pinch_onALongScreenshot_reachesItsOriginalPixels() {
        val screenshot = Size(1080f, 12000f)
        val zoom = ZoomState(screenshot)
        composeTestRule.setContent { Box(Modifier.fillMaxSize().zoomable(zoom).testTag("zoom")) }

        repeat(2) {
            composeTestRule.onNodeWithTag("zoom").performTouchInput {
                pinch(center - Offset(10f, 0f), center - Offset(150f, 0f), center + Offset(10f, 0f), center + Offset(150f, 0f))
            }
            composeTestRule.waitForIdle()
        }

        val viewport = composeTestRule.onNodeWithTag("zoom").fetchSemanticsNode().size
        val fit = min(viewport.width / screenshot.width, viewport.height / screenshot.height)
        val shownWidth = screenshot.width * fit * zoom.transform.scale
        assertTrue("shown $shownWidth px wide", shownWidth >= screenshot.width)
    }

    @Test
    fun flick_whileZoomed_keepsGlidingAfterTheFingerLifts() {
        val zoom = ZoomState(landscape)
        composeTestRule.setContent { Box(Modifier.fillMaxSize().zoomable(zoom).testTag("zoom")) }
        composeTestRule.onNodeWithTag("zoom").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithTag("zoom").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-5f, 0f)) }
            repeat(9) { moveBy(Offset(5f, 0f)) }
            up()
        }
        val released = zoom.transform.offset.x
        composeTestRule.mainClock.advanceTimeBy(2_000)

        assertTrue("let go at $released, came to rest at ${zoom.transform.offset.x}", zoom.transform.offset.x > released)
    }

    @Test
    fun swipe_atFit_pagesTheParentPager() {
        val pager = showPager(listOf(ZoomState(landscape), ZoomState(landscape)))

        composeTestRule.onNodeWithTag("page0").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()

        assertEquals(1, pager.currentPage)
    }

    @Test
    fun swipe_whileZoomed_pansFirst_andPagesOnceTheEdgeIsShown() {
        val zoom = ZoomState(landscape)
        val pager = showPager(listOf(zoom, ZoomState(landscape)))
        composeTestRule.onNodeWithTag("page0").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()
        val before = zoom.transform.offset.x

        composeTestRule.onNodeWithTag("page0").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()

        assertEquals(0, pager.currentPage)
        assertTrue("panned left from $before to ${zoom.transform.offset.x}", zoom.transform.offset.x < before)

        composeTestRule.onNodeWithTag("page0").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()

        assertEquals(1, pager.currentPage)
    }

    @Test
    fun swipe_whileZoomed_pagesBackOnceTheLeftEdgeIsShown() {
        val zoom = ZoomState(landscape)
        val pager = showPager(listOf(ZoomState(landscape), zoom))
        composeTestRule.onNodeWithTag("page0").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("page1").performTouchInput { doubleClick(center) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("page1").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        assertEquals(1, pager.currentPage)

        composeTestRule.onNodeWithTag("page1").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        assertEquals(0, pager.currentPage)
    }
}
