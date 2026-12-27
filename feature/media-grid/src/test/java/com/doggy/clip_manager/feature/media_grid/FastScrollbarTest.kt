package com.doggy.clip_manager.feature.media_grid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h640dp")
class FastScrollbarTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = LazyGridState()

    private fun showGrid(items: Int) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            Box(Modifier.size(300.dp, 600.dp)) {
                LazyVerticalGrid(GridCells.Fixed(3), state = state) {
                    items(items) { Text("item $it", Modifier.height(100.dp)) }
                }
                FastScrollbar(state, Modifier.align(Alignment.TopEnd))
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
    }

    private fun flingUp() {
        composeTestRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp(startY = 1_000f.coerceAtMost(bottom - 1), endY = top + 100f, durationMillis = 400) }
    }

    private fun settle() = composeTestRule.mainClock.advanceTimeUntil(10_000) { !state.isScrollInProgress }

    private fun bar() = composeTestRule.onAllNodesWithContentDescription("빠른 스크롤")

    @Test
    fun scrolling_showsTheBarAndItHidesAfterASecondAndAHalf() {
        showGrid(items = 900)
        bar().assertCountEquals(0)

        flingUp()
        settle()

        composeTestRule.mainClock.advanceTimeBy(1_300)
        composeTestRule.onNodeWithContentDescription("빠른 스크롤").assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeTestRule.mainClock.advanceTimeBy(900)
        bar().assertCountEquals(0)
    }

    @Test
    fun draggingTheBar_movesThroughTheWholeList() {
        showGrid(items = 900)
        flingUp()
        settle()

        composeTestRule.onNodeWithContentDescription("빠른 스크롤").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 5f)) }
        }
        composeTestRule.mainClock.advanceTimeBy(5_000)
        composeTestRule.onNodeWithContentDescription("빠른 스크롤").assertIsDisplayed()
        val partWay = state.firstVisibleItemIndex
        composeTestRule.onNodeWithContentDescription("빠른 스크롤").performTouchInput { moveBy(Offset(0f, 2_000f)) }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()

        assertTrue("$partWay", partWay in 30..600)
        composeTestRule.onNodeWithText("item 899").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("빠른 스크롤").performTouchInput { up() }
        composeTestRule.mainClock.advanceTimeBy(2_500)
        bar().assertCountEquals(0)
    }

    @Test
    fun listThatFitsTheScreen_hasNoBar() {
        showGrid(items = 6)

        flingUp()
        composeTestRule.mainClock.advanceTimeByFrame()

        bar().assertCountEquals(0)
    }

    @Test
    fun theLastRow_isTheEndOfTheBar_evenWithRoomAroundTheRows() {
        composeTestRule.setContent {
            LazyVerticalGrid(
                GridCells.Fixed(3),
                Modifier.size(300.dp, 600.dp),
                state = state,
                contentPadding = PaddingValues(vertical = 40.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(30) { Text("item $it", Modifier.height(100.dp)) }
            }
        }

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(29)

        composeTestRule.onNodeWithText("item 29").assertIsDisplayed()
        assertEquals(1f, checkNotNull(state.layoutInfo.rowWindow()).run { firstRow / (rows - shownRows) }, 0.001f)
    }

    @Test
    fun rowWindow_mapsBothEndsOfTheBarToBothEndsOfTheList() {
        val window = RowWindow(columns = 3, rows = 100, firstRow = 45f, rowHeight = 200f, shownRows = 10f)

        assertEquals(0.5f, window.position, 0.001f)
        assertEquals(0.1f, window.shownFraction, 0.001f)
        assertEquals(0 to 0, window.placeAt(0f))
        assertEquals(135 to 0, window.placeAt(0.5f))
        assertEquals(270 to 0, window.placeAt(1f))
        assertEquals(66 to 100, window.placeAt(0.25f))
    }
}
