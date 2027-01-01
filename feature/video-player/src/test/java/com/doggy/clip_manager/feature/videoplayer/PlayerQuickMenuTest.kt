package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerQuickMenuTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun openMenu(state: PlayerUiState = harnessBaseState, calls: Calls = Calls()) {
        rule.setPlayer(state, calls)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    @Test
    fun moreButton_opensMenuWithVideoInfo() {
        rule.setPlayer(harnessBaseState, Calls())
        rule.onAllNodesWithText("1.5 GB").assertCountEquals(1)

        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("동영상 정보").assertExists()
        rule.onNodeWithText("Test Video.mp4").assertExists()
        rule.onNodeWithText("/sdcard/test/video").assertExists()
        rule.onNodeWithText("1920 × 1080").assertExists()
        rule.onNodeWithText("69.6 Mbps").assertExists()
        rule.onAllNodesWithText("1.5 GB").assertCountEquals(2)
    }

    @Test
    fun menu_marksTheCurrentRepeatMode() {
        openMenu(harnessBaseState.copy(repeatMode = RepeatMode.ALL))

        rule.onNodeWithText("전체 반복").assertIsSelected()
        rule.onNodeWithText("반복 안 함").assertIsNotSelected()
        rule.onNodeWithText("한 개 반복").assertIsNotSelected()
    }

    @Test
    fun choosingRepeatOne_reportsTheNewMode() {
        val calls = Calls()
        openMenu(calls = calls)

        rule.onNodeWithText("한 개 반복").performClick()

        assertEquals(listOf(RepeatMode.ONE), calls.repeatModes)
    }

    @Test
    fun unknownResolution_omitsTheResolutionRow() {
        openMenu(harnessBaseState.copy(info = VideoInfo("/sdcard/test/video/a.mp4", 0, 0, 0L)))

        rule.onNodeWithText("해상도").assertDoesNotExist()
        rule.onNodeWithText("a.mp4").assertExists()
    }

    @Test
    fun averageBitrate_isSizeOverDurationAndUnknownWithoutEither() {
        assertEquals(8.0, checkNotNull(averageBitrateMbps(sizeBytes = 60_000_000, durationMs = 60_000)), 1e-9)
        assertNull(averageBitrateMbps(sizeBytes = null, durationMs = 60_000))
        assertNull(averageBitrateMbps(sizeBytes = 60_000_000, durationMs = 0))
    }

    @Test
    fun screenshot_quickMenu() {
        rule.setPlayer(harnessBaseState.copy(repeatMode = RepeatMode.ONE, tracks = fixtureTracks), Calls(), withFileActions = true)
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/PlayerPaneLayout_P7_quickMenu.png")
    }

    @Test
    fun screenshot_subtitleSyncShiftedLater() {
        openMenu(harnessBaseState.copy(tracks = fixtureTracks.copy(subtitleOffsetMs = 300)))
        captureScreenRoboImage("src/test/screenshots/PlayerPaneLayout_P10_subtitleSync.png")
    }
}
