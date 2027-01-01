package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerFileActionsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun openMenu() {
        rule.onNode(desc(Desc.MORE)).performClick()
        rule.waitForIdle()
    }

    private fun choose(label: String) {
        openMenu()
        rule.onNodeWithText(label).performClick()
        rule.waitForIdle()
    }

    @Test
    fun quickMenu_offersShareOpenWithAndDeleteForTheOpenFile() {
        rule.setPlayer(harnessBaseState, Calls(), withFileActions = true)
        openMenu()

        rule.onNodeWithText("공유").assertExists()
        rule.onNodeWithText("다른 앱으로 열기").assertExists()
        rule.onNodeWithText("삭제").assertExists()
    }

    @Test
    fun eachFileAction_runsOnceAndClosesTheMenu() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls, withFileActions = true)

        choose("공유")
        rule.onNodeWithText("재생 속도").assertDoesNotExist()
        choose("다른 앱으로 열기")
        rule.onNodeWithText("재생 속도").assertDoesNotExist()
        choose("삭제")
        rule.onNodeWithText("재생 속도").assertDoesNotExist()

        assertEquals(listOf(1, 1, 1), listOf(calls.shares, calls.openWiths, calls.deletes))
    }

    @Test
    fun playerWithoutAFileHost_hasNoFileActions() {
        rule.setPlayer(harnessBaseState, Calls())
        openMenu()

        rule.onNodeWithText("재생 속도").assertExists()
        rule.onNodeWithText("공유").assertDoesNotExist()
        rule.onNodeWithText("삭제").assertDoesNotExist()
    }
}
