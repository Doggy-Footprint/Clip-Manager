package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerSubtitlesUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val line = "자막이 이렇게 보입니다"
    private val subtitled = harnessBaseState.copy(subtitles = Subtitles.SHOWN, subtitleText = line)

    private fun subtitle() = rule.onNodeWithText(line, useUnmergedTree = true)

    private fun openMenu() {
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    @Test
    fun cue_sitsAboveTheControlRowWhileControlsShow() {
        rule.setPlayer(subtitled, Calls())

        val text = subtitle().getBoundsInRoot()
        val play = rule.onNode(desc("재생")).getBoundsInRoot()
        assertTrue("subtitle $text must end above the controls $play", text.bottom <= play.top)
    }

    @Test
    fun cue_dropsTowardTheBottomWhenControlsHide() {
        rule.setPlayer(subtitled.copy(controlsVisible = false), Calls())

        val text = subtitle().getBoundsInRoot()
        val root = rule.onRoot().getBoundsInRoot()
        assertTrue("subtitle $text must sit in the bottom fifth of $root", text.top >= root.bottom * 0.8f)
    }

    @Test
    fun noCueAtThisMoment_drawsNothing() {
        rule.setPlayer(subtitled.copy(subtitleText = null), Calls())

        subtitle().assertDoesNotExist()
    }

    @Test
    fun menuSwitch_turnsShownSubtitlesOff() {
        val calls = Calls()
        rule.setPlayer(subtitled, calls)
        openMenu()

        rule.onNodeWithText("자막 표시").assertIsOn().performClick()

        assertEquals(listOf(false), calls.subtitleToggles)
    }

    @Test
    fun menuSwitch_turnsHiddenSubtitlesOn() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(subtitles = Subtitles.HIDDEN), calls)
        openMenu()

        rule.onNodeWithText("자막 표시").assertIsOff().performClick()

        assertEquals(listOf(true), calls.subtitleToggles)
    }

    @Test
    fun menuSwitch_withoutSidecarFile_isDisabledAndSaysWhy() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(subtitles = Subtitles.NONE), calls)
        openMenu()

        rule.onNodeWithText("자막 표시").assertIsNotEnabled().performClick()
        rule.onNodeWithText("같은 이름의 .srt 파일이 없습니다").assertExists()
        assertEquals(emptyList<Boolean>(), calls.subtitleToggles)
    }

    @Test
    fun screenshot_subtitleAboveControls() {
        rule.setPlayer(subtitled.copy(subtitleText = "첫 줄 자막\n두 번째 줄 자막"), Calls())
        rule.onRoot().captureRoboImage("src/test/screenshots/PlayerPaneLayout_P9_subtitle.png")
    }
}
