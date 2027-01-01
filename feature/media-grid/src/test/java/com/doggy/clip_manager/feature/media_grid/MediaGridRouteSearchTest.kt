package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h640dp")
@OptIn(ExperimentalTestApi::class)
class MediaGridRouteSearchTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    private fun harness() = GridRouteHarness(
        composeTestRule,
        GridBackend(
            mediaEntry("beach.mp4"),
            mediaEntry("city.mp4"),
            mediaEntry("beach.mp3", MediaKind.AUDIO),
            mediaEntry("song.mp3", MediaKind.AUDIO),
        ).viewModel(),
    )

    private fun search(text: String) {
        composeTestRule.onNodeWithContentDescription("검색").performClick()
        composeTestRule.onNodeWithTag(GRID_SEARCH_FIELD_TAG).assertIsFocused().performTextInput(text)
    }

    @Test
    fun typing_narrowsTheListAndSaysWhenNothingMatches() {
        val grid = harness()
        grid.awaitText("city.mp4")

        search("bea")

        grid.awaitNoText("city.mp4")
        composeTestRule.onNodeWithText("beach.mp4").assertIsDisplayed()
        composeTestRule.onNodeWithTag(GRID_SEARCH_FIELD_TAG).performTextInput("zzz")
        grid.awaitText("조건에 맞는 파일이 없습니다")
    }

    @Test
    fun back_clearsTheSearchOfTheOpenTabOnly() {
        val grid = harness()
        grid.awaitText("city.mp4")
        search("beach")
        grid.awaitNoText("city.mp4")
        grid.open(MediaKind.AUDIO)
        grid.awaitText("song.mp3")
        search("beach")
        grid.awaitNoText("song.mp3")

        grid.goBack()

        grid.awaitText("song.mp3")
        assertFalse(composeTestRule.activity.isFinishing)
        assertEquals("beach", grid.viewModel.filter(MediaKind.VIDEO).value.search)
        grid.open(MediaKind.VIDEO)
        composeTestRule.onNodeWithTag(GRID_SEARCH_FIELD_TAG).assertIsDisplayed()
        composeTestRule.onNodeWithText("beach.mp4").assertIsDisplayed()
        grid.goBack()
        grid.awaitText("city.mp4")
        composeTestRule.onAllNodesWithTag(GRID_SEARCH_FIELD_TAG).assertCountEquals(0)
        grid.goBack()
        assertTrue(composeTestRule.activity.isFinishing)
    }

    @Test
    fun back_leavesTheSearchAloneWhileAFileIsOpen() {
        val grid = harness()
        grid.awaitText("city.mp4")
        search("beach")
        composeTestRule.runOnUiThread { grid.navigator.open(OpenRequest.Video("/storage/emulated/0/Movies/beach.mp4"), emptyList()) }
        composeTestRule.waitForIdle()

        grid.goBack()

        assertEquals("beach", grid.viewModel.filter(MediaKind.VIDEO).value.search)
    }

    @Test
    fun closeButton_endsTheSearch() {
        val grid = harness()
        grid.awaitText("city.mp4")
        search("beach")
        grid.awaitNoText("city.mp4")

        composeTestRule.onNodeWithContentDescription("검색 닫기").performClick()

        grid.awaitText("city.mp4")
        assertNull(grid.viewModel.filter(MediaKind.VIDEO).value.search)
    }

    @Test
    fun choosingTheShownSortAgain_turnsTheOrderAround() {
        val grid = harness()
        grid.open(MediaKind.AUDIO)
        grid.awaitText("이름 ↑")

        composeTestRule.onNodeWithText("이름 ↑").performClick()
        composeTestRule.onNodeWithText("크기").assertIsDisplayed()
        composeTestRule.onNodeWithText("길이").performClick()

        grid.awaitText("길이 ↓")
        composeTestRule.onNodeWithText("길이 ↓").performClick()
        composeTestRule.onNodeWithText("이름").performClick()
        grid.awaitText("이름 ↑")
    }
}
