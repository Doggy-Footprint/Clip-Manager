package com.doggy.clip_manager.feature.mainlayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** V11 (F11, Q5): back/forward buttons are disabled with empty history, enabled when the state says so. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class PlayerSeekButtonsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun seekButtons_V11_emptyStack_bothDisabledAndClicksIgnored() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(canSeekBack = false, canSeekForward = false), calls)

        rule.onNode(desc(Desc.SEEK_BACK)).assertIsNotEnabled().performClick()
        rule.onNode(desc(Desc.SEEK_FORWARD)).assertIsNotEnabled().performClick()

        assertEquals(0, calls.backs)
        assertEquals(0, calls.forwards)
    }

    @Test
    fun seekButtons_V11_afterRecord_backEnabledForwardDisabled() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(canSeekBack = true, canSeekForward = false), calls)

        rule.onNode(desc(Desc.SEEK_BACK)).assertIsEnabled().performClick()
        rule.onNode(desc(Desc.SEEK_FORWARD)).assertIsNotEnabled()

        assertEquals(1, calls.backs)
        assertEquals(0, calls.forwards)
    }

    @Test
    fun seekButtons_V11_forwardOnly_forwardEnabledBackDisabled() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(canSeekBack = false, canSeekForward = true), calls)

        rule.onNode(desc(Desc.SEEK_FORWARD)).assertIsEnabled().performClick()
        rule.onNode(desc(Desc.SEEK_BACK)).assertIsNotEnabled()

        assertEquals(0, calls.backs)
        assertEquals(1, calls.forwards)
    }
}
