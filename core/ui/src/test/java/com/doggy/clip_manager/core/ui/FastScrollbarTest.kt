package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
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
        assertEquals(1f, shownWindow().position, 0.001f)
    }

    private fun shownWindow() = checkNotNull(state.layoutInfo.scrollWindow())

    private fun showTallCardAbove(items: Int, columns: Int, cardHeight: Dp = 250.dp) {
        composeTestRule.setContent {
            Box(Modifier.size(300.dp, 600.dp)) {
                LazyVerticalGrid(
                    GridCells.Fixed(columns),
                    state = state,
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("card", Modifier.height(cardHeight)) }
                    items(items) { Text("item $it", Modifier.height(50.dp)) }
                }
                FastScrollbar(state, Modifier.align(Alignment.TopEnd))
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun positionsWhileScrollingDown(): List<Float> = buildList {
        add(shownWindow().position)
        while (state.canScrollForward) {
            composeTestRule.runOnIdle { state.dispatchRawDelta(20f) }
            composeTestRule.waitForIdle()
            add(shownWindow().position)
        }
    }

    @Test
    fun tallFirstRow_neverMovesTheBarBackWhileTheListGoesDown() {
        showTallCardAbove(items = 40, columns = 1)

        val positions = positionsWhileScrollingDown()

        assertEquals(0f, positions.first(), 0.001f)
        assertEquals(1f, positions.last(), 0.001f)
        assertEquals(emptyList<Pair<Float, Float>>(), positions.zipWithNext().filter { (before, after) -> after < before })
    }

    @Test
    fun placeOfTheBar_leadsBackToTheRowsOnScreen() {
        showTallCardAbove(items = 400, columns = 4)
        composeTestRule.runOnIdle { state.requestScrollToItem(201, 10) }
        composeTestRule.waitForIdle()

        assertEquals(201 to 10, shownWindow().run { placeAt(position) })
    }

    private fun showShortSections(sections: Int) {
        composeTestRule.setContent {
            Box(Modifier.size(300.dp, 600.dp)) {
                LazyVerticalGrid(GridCells.Fixed(8), state = state) {
                    repeat(sections) { section ->
                        item(span = { GridItemSpan(maxLineSpan) }) { Text("section $section", Modifier.height(30.dp)) }
                        items(1 + section % 11) { Text("$it", Modifier.height(50.dp)) }
                    }
                }
                FastScrollbar(state, Modifier.align(Alignment.TopEnd))
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun sectionHeaders_neverMoveTheBarBackWhileTheListGoesDown() {
        showShortSections(sections = 30)

        val positions = positionsWhileScrollingDown()

        assertEquals(0f, positions.first(), 0.001f)
        assertEquals(1f, positions.last(), 0.001f)
        assertEquals(emptyList<Pair<Float, Float>>(), positions.zipWithNext().filter { (before, after) -> after < before })
    }

    @Test
    fun draggingDownOverSectionHeaders_neverGoesBackByMoreThanARow() {
        showShortSections(sections = 200)
        composeTestRule.mainClock.autoAdvance = false
        flingUp()
        settle()
        val bar = composeTestRule.onNodeWithContentDescription("빠른 스크롤")
        bar.performTouchInput { down(center) }

        val firstItems = List(40) {
            bar.performTouchInput { moveBy(Offset(0f, 10f)) }
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.mainClock.advanceTimeByFrame()
            state.firstVisibleItemIndex
        }

        assertTrue("$firstItems", firstItems.last() > firstItems.first() + 300)
        assertEquals("$firstItems", emptyList<Pair<Int, Int>>(), firstItems.zipWithNext().filter { (before, after) -> after < before - 8 })
    }

    @Test
    fun draggingBackToTheTop_showsAllOfATallFirstRow() {
        showTallCardAbove(items = 10_000, columns = 1)
        composeTestRule.mainClock.autoAdvance = false
        flingUp()
        settle()

        composeTestRule.onNodeWithContentDescription("빠른 스크롤").performTouchInput {
            down(center)
            moveBy(Offset(0f, 200f))
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()
        val farDown = state.firstVisibleItemIndex
        composeTestRule.onNodeWithContentDescription("빠른 스크롤").performTouchInput { moveBy(Offset(0f, -2_000f)) }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeByFrame()

        assertTrue("$farDown", farDown > 1_000)
        assertEquals(0 to 0, state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset)
        composeTestRule.onNodeWithText("card").assertIsDisplayed()
    }

    @Test
    fun scrollWindow_mapsBothEndsOfTheBarToBothEndsOfTheList() {
        val window = ScrollWindow(totalItems = 300, columns = 3, itemsAbove = 135f, itemsBelow = 135f, shownRows = List(10) { ShownRow(135 + it * 3, 3, it * 200, 200) })

        assertEquals(0.5f, window.position, 0.001f)
        assertEquals(0.1f, window.shownFraction, 0.001f)
        assertEquals(0 to 0, window.placeAt(0f))
        assertEquals(135 to 0, window.placeAt(0.5f))
        assertEquals(270 to 0, window.placeAt(1f))
        assertEquals(66 to 100, window.placeAt(0.25f))
    }
}
