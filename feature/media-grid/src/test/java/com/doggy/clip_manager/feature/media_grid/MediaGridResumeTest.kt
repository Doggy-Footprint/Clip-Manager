package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h640dp")
@OptIn(ExperimentalTestApi::class)
class MediaGridResumeTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    private val first = mediaEntry("first.mp4", lengthMs = 100_000)
    private val second = mediaEntry("second.mp4", lengthMs = 200_000)
    private val song = mediaEntry("song.mp3", MediaKind.AUDIO, lengthMs = 60_000)
    private val backend = GridBackend(first, second, song)

    private fun played(vararg positions: Pair<MediaEntry, Long>) =
        runBlocking { positions.forEachIndexed { index, (entry, position) -> backend.played(entry, position, atMs = index + 1L) } }

    @Test
    fun theFilePlayedLast_canBeGoneOnWithFromTheTopOfItsTab() {
        played(first to 40_000, second to 80_000, song to 30_000)
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("보던 영상 · 2:00 남음")

        composeTestRule.onNodeWithText("보던 영상 · 2:00 남음").performClick()

        val request = OpenRequest.Video(checkNotNull(second.filePath))
        assertEquals(request, grid.navigator.opened.single().request)
        assertEquals(2, grid.navigator.opened.single().queue.size)
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("보던 영상", substring = true).assertCountEquals(0)
    }

    @Test
    fun everyCard_tellsHowMuchOfItWasPlayed() {
        played(first to 40_000, second to 199_000)
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("first.mp4")

        composeTestRule.onNodeWithContentDescription("40% 재생함").assertExists()
        composeTestRule.onNodeWithContentDescription("100% 재생함").assertExists()
        composeTestRule.onAllNodesWithText("보던 영상", substring = true).assertCountEquals(0)
    }

    @Test
    fun whileSomethingIsOpen_theRowStaysAway_soThatTheCardsDoNotMove() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("second.mp4")
        composeTestRule.onNodeWithText("second.mp4").performClick()

        played(first to 40_000)

        grid.awaitDescription("40% 재생함")
        composeTestRule.onAllNodesWithText("보던 영상", substring = true).assertCountEquals(0)
    }

    @Test
    fun hidingTheRow_keepsItAwayUntilSomethingElseIsPlayed() {
        played(first to 40_000)
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("보던 영상 · 1:00 남음")

        composeTestRule.onNodeWithContentDescription("이 줄 숨기기").performClick()
        grid.awaitNoText("보던 영상 · 1:00 남음")
        composeTestRule.onNodeWithContentDescription("40% 재생함").assertExists()

        runBlocking { backend.played(second, 80_000, atMs = 9) }
        grid.awaitText("보던 영상 · 2:00 남음")
    }

    @Test
    fun soundsHaveTheirOwnRow_andASearchHidesIt() {
        played(song to 30_000)
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.open(MediaKind.AUDIO)
        grid.awaitText("듣던 음성 · 0:30 남음")

        composeTestRule.runOnUiThread { grid.viewModel.changeFilter(MediaKind.AUDIO) { it.copy(search = "song") } }

        grid.awaitNoText("듣던 음성 · 0:30 남음")
        composeTestRule.onAllNodesWithContentDescription("50% 재생함").assertCountEquals(1)
    }
}
