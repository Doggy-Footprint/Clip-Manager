package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h640dp")
@OptIn(ExperimentalTestApi::class)
class MediaGridLayoutTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    private val videos = (10..89).map { mediaEntry("video$it.mp4") }
    private val songs = listOf(mediaEntry("beach.mp3", MediaKind.AUDIO), mediaEntry("song.mp3", MediaKind.AUDIO))
    private val backend = GridBackend(*(videos + songs).toTypedArray())

    private fun topOf(name: String) = composeTestRule.onNodeWithText(name).getUnclippedBoundsInRoot().top

    private fun assertBelowEachOther(first: String, second: String) = assertTrue(topOf(first) + 40.dp <= topOf(second))

    private fun assertBesideEachOther(first: String, second: String) = assertEquals(topOf(first).value, topOf(second).value, 1f)

    private fun switchTo(label: String) {
        composeTestRule.onNodeWithContentDescription(label).performClick()
        composeTestRule.waitRunningMain(5_000) { composeTestRule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun list_putsOneFileOnEachLineAndGoesBackToTheGrid() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("video10.mp4")
        assertBesideEachOther("video10.mp4", "video11.mp4")

        switchTo("목록으로 보기")

        assertBelowEachOther("video10.mp4", "video11.mp4")
        switchTo("격자로 보기")
        assertBesideEachOther("video10.mp4", "video11.mp4")
    }

    @Test
    fun grid_fitsThreeFilesBesideEachOther_onAPhoneAndInASideColumn() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("video10.mp4")

        listOf(360.dp, 304.dp).forEach { width ->
            composeTestRule.runOnUiThread { grid.width = width }
            composeTestRule.waitForIdle()

            assertBesideEachOther("video10.mp4", "video12.mp4")
            assertBelowEachOther("video10.mp4", "video13.mp4")
        }
    }

    private fun toolsFromStartToEnd() = listOf("검색", "필터", "목록으로 보기")
        .map { composeTestRule.onNodeWithContentDescription(it) }
        .plus(composeTestRule.onNodeWithText("선택"))
        .map { it.getUnclippedBoundsInRoot().left }

    @Test
    @Config(qualifiers = "w1184dp-h700dp")
    fun theTabsName_isTheTitleOnlyWhereThePaneIsWide() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("video10.mp4")

        listOf(1184.dp to true, 600.dp to true, 599.dp to false).forEach { (width, titled) ->
            composeTestRule.runOnUiThread { grid.width = width }
            composeTestRule.waitForIdle()

            composeTestRule.onAllNodesWithText("동영상").assertCountEquals(if (titled) 1 else 0)
            val tools = toolsFromStartToEnd()
            assertEquals(tools.sorted(), tools)
            assertEquals(titled, tools.first() > 200.dp)
        }
    }

    @Test
    fun eachTab_keepsItsOwnLayoutInTheNextRun() {
        GridRouteHarness(composeTestRule, backend.viewModel()).awaitText("video10.mp4")
        switchTo("목록으로 보기")

        val later = backend.viewModel()
        val layouts = listOf(MediaKind.VIDEO, MediaKind.IMAGE).map { layoutShownBy(later, it) }

        assertEquals(listOf(CardLayout.LIST, CardLayout.GRID), layouts)
    }

    @Test
    fun rows_tellTheArtistOrTheFolderAFileIsIn() {
        val named = mediaEntry("01.mp3", MediaKind.AUDIO, "/storage/emulated/0/Music/Blue Hours/01.mp3", lengthMs = 61_000).copy(artist = "Night Bus")
        val unnamed = mediaEntry("02.mp3", MediaKind.AUDIO, "/storage/emulated/0/Music/Recordings/02.mp3", lengthMs = 62_000)
        val grid = GridRouteHarness(composeTestRule, GridBackend(named, unnamed).viewModel())
        grid.open(MediaKind.AUDIO)

        grid.awaitText("1:01 · Night Bus")
        composeTestRule.onNodeWithText("1:02 · Recordings").assertIsDisplayed()
    }

    @Test
    fun sounds_startAsAList() {
        val viewModel = backend.viewModel()

        assertEquals(CardLayout.LIST, layoutShownBy(viewModel, MediaKind.AUDIO))
        assertEquals(CardLayout.GRID, layoutShownBy(viewModel, MediaKind.VIDEO))
    }

    @Test
    @Config(qualifiers = "w1184dp-h700dp")
    fun aWideList_putsFilesBesideEachOther() {
        GridRouteHarness(composeTestRule, backend.viewModel()).awaitText("video10.mp4")

        switchTo("목록으로 보기")

        assertBesideEachOther("video10.mp4", "video11.mp4")
        assertBesideEachOther("video10.mp4", "video12.mp4")
        assertBelowEachOther("video10.mp4", "video13.mp4")
    }

    @Test
    @Config(qualifiers = "w1184dp-h700dp")
    fun theOpenedFile_staysInViewWhenTheListMakesRoomForIt() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("video40.mp4")

        composeTestRule.onNodeWithText("video40.mp4").performClick()
        composeTestRule.runOnUiThread { grid.width = 360.dp }

        grid.awaitText("video40.mp4")
        composeTestRule.onNodeWithText("video40.mp4").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("video10.mp4").assertCountEquals(0)
    }

    private fun layoutShownBy(viewModel: MediaGridViewModel, kind: MediaKind): CardLayout =
        runBlocking { viewModel.uiState(kind).filterIsInstance<MediaGridUiState.Success>().first().layout }

    @Test
    fun switching_keepsThePlaceInTheListing() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("video10.mp4")
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(videos.indexOfFirst { it.displayName == "video70.mp4" })
        grid.awaitText("video70.mp4")

        switchTo("목록으로 보기")

        composeTestRule.onAllNodesWithText("video10.mp4").assertCountEquals(0)
        val shown = videos.map { it.displayName }.filter { composeTestRule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("$shown", shown.first() in "video50.mp4".."video70.mp4")
    }

    @Test
    fun row_opensItsFileAndIsSelectedByALongPress() {
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("video10.mp4")
        switchTo("목록으로 보기")

        composeTestRule.onNodeWithText("video11.mp4").performClick()

        assertEquals(OpenRequest.Video("/storage/emulated/0/Movies/video11.mp4"), grid.navigator.opened.single().request)
        composeTestRule.onNodeWithText("video12.mp4").performTouchInput { longClick() }
        composeTestRule.onNodeWithText("video12.mp4").assertIsSelected()
        assertEquals(listOf("video12.mp4"), grid.operations.selected.value.map { it.name })
    }

    @Test
    fun thinStrip_staysAGrid() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalCompactSideLayer provides true) {
                MediaGridScreen(
                    uiState = MediaGridUiState.Success(videos.take(3).toCards(), layout = CardLayout.LIST),
                    permissionGranted = true,
                    onRequestPermission = {},
                    onOpen = {},
                    modifier = Modifier.size(100.dp, 500.dp),
                )
            }
        }

        composeTestRule.onNodeWithText("video10.mp4").assertHeightIsAtLeast(100.dp)
        composeTestRule.onAllNodesWithContentDescription("로 보기", substring = true).assertCountEquals(0)
    }
}
