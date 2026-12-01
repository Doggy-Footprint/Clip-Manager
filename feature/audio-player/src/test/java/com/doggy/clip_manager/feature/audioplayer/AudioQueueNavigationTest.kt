package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class AudioQueueNavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val first = audio("01_orange_tone.mp3")
    private val clip = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/video/clip.mp4")))
    private val second = audio("02_second_tone.mp3")
    private val third = audio("03_low.m4a")
    private val queue = listOf(first, clip, second, third)

    @Test
    fun middleOfQueue_bothButtonsEnabled() {
        rule.setScreen(FakeNavigator(second, queue), FakeAudioPlayer())

        rule.onNodeWithContentDescription("이전 파일").assertIsEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsEnabled()
    }

    @Test
    fun firstOfQueue_previousDisabledButShown() {
        rule.setScreen(FakeNavigator(first, queue), FakeAudioPlayer())

        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsEnabled()
    }

    @Test
    fun openedWithoutQueue_bothButtonsDisabled() {
        rule.setScreen(FakeNavigator(second), FakeAudioPlayer())

        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsNotEnabled()
    }

    @Test
    fun previous_skipsOtherKindsAndLoadsTheNeighbor() {
        val navigator = FakeNavigator(second, queue)
        val player = FakeAudioPlayer()
        rule.setScreen(navigator, player)

        rule.onNodeWithContentDescription("이전 파일").performClick()
        rule.waitForIdle()

        assertEquals(first, navigator.openState.current)
        assertEquals(listOf(second.path, first.path), player.loads)
    }

    @Test
    fun trackEnd_opensAndLoadsTheNextFile() {
        val navigator = FakeNavigator(second, queue)
        val player = FakeAudioPlayer()
        rule.setScreen(navigator, player)

        rule.runOnIdle { player.complete() }
        rule.waitForIdle()

        assertEquals(third, navigator.openState.current)
        assertEquals(listOf(second.path, third.path), player.loads)
    }

    @Test
    fun trackEnd_atTheLastFile_staysPut() {
        val navigator = FakeNavigator(third, queue)
        val player = FakeAudioPlayer()
        rule.setScreen(navigator, player)

        rule.runOnIdle { player.complete() }
        rule.waitForIdle()

        assertEquals(third, navigator.openState.current)
        assertEquals(listOf(third.path), player.loads)
    }
}
