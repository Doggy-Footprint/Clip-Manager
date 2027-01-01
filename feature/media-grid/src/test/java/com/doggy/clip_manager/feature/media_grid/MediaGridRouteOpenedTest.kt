package com.doggy.clip_manager.feature.media_grid

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenSlot
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h640dp")
@OptIn(ExperimentalTestApi::class)
class MediaGridRouteOpenedTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

    private val notSelected = SemanticsMatcher("is not selected") { it.config.getOrNull(SemanticsProperties.Selected) != true }

    private val videos = (1..90).map { mediaEntry("clip $it.mp4") }

    @Test
    fun enteringATab_showsTheLastOpenedFileOnceAndThenKeepsThePlace() {
        val backend = GridBackend(*videos.toTypedArray(), mediaEntry("song.mp3", MediaKind.AUDIO))
        runBlocking { backend.settings.update { it.copy(lastOpened = mapOf(MediaKind.VIDEO to checkNotNull(videos[69].filePath))) } }
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())

        grid.awaitText("clip 70.mp4")
        composeTestRule.onNodeWithText("clip 70.mp4").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeTestRule.onNodeWithText("clip 1.mp4").assertIsDisplayed()
        grid.open(MediaKind.AUDIO)
        grid.awaitText("song.mp3")
        grid.open(MediaKind.VIDEO)
        composeTestRule.runOnUiThread { grid.viewModel.reload() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("clip 1.mp4").assertIsDisplayed()
    }

    @Test
    fun enteringTheImageTab_findsTheLastOpenedPhotoBelowTheMonthHeaders() {
        val photos = (1..90).map { mediaEntry("photo $it.jpg", MediaKind.IMAGE, modifiedSeconds = 1_800_000_000L - it * 2_000_000L) }
        val backend = GridBackend(*photos.toTypedArray())
        runBlocking {
            backend.settings.update {
                it.choosingSort(MediaKind.IMAGE, GridSort.MODIFIED).copy(lastOpened = mapOf(MediaKind.IMAGE to checkNotNull(photos[69].filePath)))
            }
        }
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.open(MediaKind.IMAGE)

        grid.awaitText("photo 70.jpg")

        composeTestRule.onNodeWithText("photo 70.jpg").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeTestRule.onAllNodes(isHeading())[0].assertIsDisplayed()
    }

    @Test
    fun lastOpenedFileThatIsGone_leavesTheListAtItsTop() {
        val backend = GridBackend(*videos.toTypedArray())
        runBlocking { backend.settings.update { it.copy(lastOpened = mapOf(MediaKind.VIDEO to "/storage/emulated/0/Movies/gone.mp4")) } }
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())

        grid.awaitText("clip 1.mp4")

        composeTestRule.onNodeWithText("clip 1.mp4").assertIsDisplayed()
    }

    @Test
    fun fileOpenedNextInTheViewer_isTheOneRemembered() {
        val backend = GridBackend(*videos.take(3).toTypedArray())
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("clip 1.mp4")

        composeTestRule.onNodeWithText("clip 1.mp4").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread { grid.navigator.openAdjacent(OpenRequest.Video(checkNotNull(videos[0].filePath)), 1) }

        composeTestRule.waitRunningMain(5_000) { runBlocking { grid.viewModel.lastOpened(MediaKind.VIDEO) } == videos[1].filePath }
    }

    @Test
    fun mergedCard_opensItsFirstFileAndQueuesOnceForTheVideoPlayer() {
        val backend = GridBackend(*videos.take(3).toTypedArray())
        runBlocking { backend.merged(videos[2], videos[0]) }
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("clip 3.mp4 외 1개")

        composeTestRule.onNodeWithText("clip 3.mp4 외 1개").performClick()
        composeTestRule.waitForIdle()

        val merged = OpenRequest.Video(checkNotNull(videos[2].filePath))
        val alone = OpenRequest.Video(checkNotNull(videos[1].filePath))
        assertEquals(OpenSlot(merged, listOf(alone, merged)), grid.navigator.opened.single())
    }

    @Test
    fun mergedCard_isMarkedAsOpenWhileAnyOfItsFilesPlays() {
        val backend = GridBackend(*videos.take(4).toTypedArray())
        runBlocking { backend.merged(videos[2], videos[0], videos[3]) }
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.awaitText("clip 3.mp4 외 2개")
        val merged = composeTestRule.onNodeWithText("clip 3.mp4 외 2개")
        val alone = composeTestRule.onNodeWithText("clip 2.mp4")
        fun play(video: Int) {
            composeTestRule.runOnUiThread { grid.navigator.open(OpenRequest.Video(checkNotNull(videos[video].filePath)), emptyList()) }
            composeTestRule.waitForIdle()
        }

        for (member in listOf(0, 3, 2)) {
            play(member)
            merged.assertIsSelected()
            alone.assert(notSelected)
        }
        play(1)
        alone.assertIsSelected()
        merged.assert(notSelected)
        play(3)
        composeTestRule.runOnUiThread { grid.navigator.closeVideo() }
        composeTestRule.waitForIdle()
        merged.assertIsSelected()
    }

    @Test
    fun mergedAudioCard_queuesEveryFileInMergedOrder() {
        val songs = (1..3).map { mediaEntry("song $it.mp3", MediaKind.AUDIO, path = "/storage/emulated/0/Music/song $it.mp3") }
        val backend = GridBackend(*songs.toTypedArray())
        runBlocking { backend.merged(songs[1], songs[0]) }
        val grid = GridRouteHarness(composeTestRule, backend.viewModel())
        grid.open(MediaKind.AUDIO)
        grid.awaitText("song 2.mp3 외 1개")

        composeTestRule.onNodeWithText("song 2.mp3 외 1개").performClick()
        composeTestRule.waitForIdle()

        val requests = listOf(songs[1], songs[0], songs[2]).map { OpenRequest.File(FileOperationSource.Local(File(checkNotNull(it.filePath)))) }
        assertEquals(OpenSlot(requests.first(), requests), grid.navigator.opened.single())
    }

    @Test
    fun fileThatNamesItsViewer_opensThere() {
        val extra = mediaEntry("trip.mts").copy(opensAs = ViewerKind.VIDEO)
        val grid = GridRouteHarness(composeTestRule, GridBackend(extra).viewModel())
        grid.awaitText("trip.mts")

        composeTestRule.onNodeWithText("trip.mts").performClick()
        composeTestRule.waitForIdle()

        val request = OpenRequest.File(FileOperationSource.Local(File(checkNotNull(extra.filePath))), ViewerKind.VIDEO)
        assertEquals(OpenSlot(request, listOf(request)), grid.navigator.opened.single())
    }

    @Test
    fun narrowingTheList_startsItFromTheTop() {
        val grid = GridRouteHarness(composeTestRule, GridBackend(*videos.toTypedArray()).viewModel())
        grid.awaitText("clip 1.mp4")
        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(80)
        grid.awaitNoText("clip 1.mp4")

        composeTestRule.runOnUiThread { grid.viewModel.changeFilter(MediaKind.VIDEO) { it.copy(search = "clip") } }

        grid.awaitText("clip 1.mp4")
        composeTestRule.onNodeWithText("clip 1.mp4").assertIsDisplayed()
    }
}
