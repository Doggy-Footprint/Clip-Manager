package com.doggy.clip_manager.feature.cbzreader

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CbzZoomTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val reader = CbzReaderRobot(composeTestRule)

    @Test
    fun zoomedSwipe_pansToTheEdgeFirst_thenTurnsThePage() {
        reader.show(3)
        reader.doubleTapCenter()

        reader.swipeLeft()
        reader.assertBadge("1/3")

        reader.swipeLeft()
        reader.assertBadge("2/3")
    }

    @Test
    fun zoomedSwipeBack_pansToTheLeftEdgeFirst_thenTurnsBack() {
        reader.show(3)
        reader.tapRight()
        reader.doubleTapCenter()

        reader.swipeRight()
        reader.assertBadge("2/3")

        reader.swipeRight()
        reader.assertBadge("1/3")
    }

    @Test
    fun zoomed_edgeTapsDoNothing() {
        reader.show(3)
        reader.tapRight()
        reader.doubleTapCenter()

        reader.tapLeft()
        reader.assertBadge("2/3")
        reader.tapRight()
        reader.assertBadge("2/3")
        reader.assertTopBar(false)
    }

    @Test
    fun zoomed_centreTapTogglesTheBar_stripTapOpensThePreview() {
        reader.show(3)
        reader.doubleTapCenter()

        reader.tapCenter()
        reader.assertTopBar(true)
        reader.tapCenter()
        reader.assertTopBar(false)
        reader.tapStrip()
        reader.assertPreview(true)
        reader.assertBadge("1/3")
    }

    @Test
    fun twoQuickTapsOnTheRightEdge_turnTwoPages_andLeaveThePageAtFit() {
        reader.show(4)

        reader.doubleTapRight()
        reader.assertBadge("3/4")
        reader.assertTopBar(false)

        reader.tapRight()
        reader.assertBadge("4/4")
    }

    @Test
    fun twoQuickTapsOnTheLeftEdge_turnTwoPagesBack_andLeaveThePageAtFit() {
        reader.show(4)
        reader.tapRight()
        reader.tapRight()
        reader.tapRight()

        reader.doubleTapLeft()
        reader.assertBadge("2/4")

        reader.tapLeft()
        reader.assertBadge("1/4")
    }

    @Test
    fun twoQuickTapsOnTheEdgeOfTheLastPage_doNotZoom() {
        reader.show(2)
        reader.tapRight()

        reader.doubleTapRight()
        reader.assertBadge("2/2")

        reader.tapLeft()
        reader.assertBadge("1/2")
    }

    @Test
    fun twoQuickSwipesOnTheLastPage_doNotZoom() {
        reader.show(2)
        reader.tapRight()

        reader.twoQuickSwipesLeft()
        reader.assertBadge("2/2")

        reader.tapLeft()
        reader.assertBadge("1/2")
    }

    @Test
    fun zoomed_doubleTapOnAnEdge_returnsToFit() {
        reader.show(3)
        reader.doubleTapCenter()

        reader.doubleTapLeft()

        reader.tapRight()
        reader.assertBadge("2/3")
    }

    @Test
    fun doubleTapAgain_returnsToFit_andEdgeTapsTurnPagesAgain() {
        reader.show(3)
        reader.doubleTapCenter()
        reader.doubleTapCenter()

        reader.tapRight()
        reader.assertBadge("2/3")
    }

    @Test
    fun pinch_zooms_withoutTurningThePageOrTogglingTheBar() {
        reader.show(3)
        composeTestRule.onNodeWithTag(CbzReaderRobot.READER).performTouchInput {
            pinch(center - Offset(10f, 0f), center - Offset(120f, 0f), center + Offset(10f, 0f), center + Offset(120f, 0f))
        }
        composeTestRule.mainClock.advanceTimeBy(CbzReaderRobot.DOUBLE_TAP_WINDOW_MS)
        composeTestRule.waitForIdle()
        reader.assertBadge("1/3")
        reader.assertTopBar(false)

        reader.tapRight()
        reader.assertBadge("1/3")
    }

    @Test
    fun pageChange_resetsZoom_onTheNewPageAndTheOldOne() {
        reader.show(3)
        reader.doubleTapCenter()
        reader.swipeLeft()
        reader.swipeLeft()
        reader.assertBadge("2/3")

        reader.tapRight()
        reader.assertBadge("3/3")
        reader.tapLeft()
        reader.tapLeft()
        reader.assertBadge("1/3")
        reader.tapRight()
        reader.assertBadge("2/3")
    }
}
