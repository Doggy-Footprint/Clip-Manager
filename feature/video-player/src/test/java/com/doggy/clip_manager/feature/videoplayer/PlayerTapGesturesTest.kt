package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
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
class PlayerTapGesturesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun tap(xFraction: Float, double: Boolean) {
        rule.onRoot().performTouchInput {
            val point = Offset(width * xFraction, centerY)
            if (double) doubleClick(point) else click(point)
        }
    }

    private fun feedback(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)

    @Test
    fun doubleTapLeftThird_seeksBackTenSecondsAndShowsBriefFeedback() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        tap(0.15f, double = true)

        assertEquals(listOf(-10_000L), calls.skips)
        assertEquals(0, calls.controlToggles)
        feedback("−10초").assertExists()
        rule.mainClock.advanceTimeBy(SEEK_FEEDBACK_MS + 100)
        feedback("−10초").assertDoesNotExist()
    }

    @Test
    fun doubleTapRightThirdTwice_seeksForwardTwiceAndAddsUpFeedback() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        tap(0.85f, double = true)
        tap(0.85f, double = true)

        assertEquals(listOf(10_000L, 10_000L), calls.skips)
        assertEquals(0, calls.controlToggles)
        feedback("+20초").assertExists()
    }

    @Test
    fun doubleTapMiddleThird_togglesPlaybackWithoutSeeking() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        tap(0.5f, double = true)

        assertEquals(1, calls.playbackToggles)
        assertEquals(emptyList<Long>(), calls.skips)
        assertEquals(0, calls.controlToggles)
    }

    @Test
    fun singleTap_togglesControlsOnlyAfterTheDoubleTapWindow() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        tap(0.15f, double = false)
        rule.mainClock.advanceTimeBy(500)

        assertEquals(1, calls.controlToggles)
        assertEquals(emptyList<Long>(), calls.skips)
        assertEquals(0, calls.playbackToggles)
    }

    @Test
    fun doubleTapOnUnopenedFile_doesNothing() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(opened = false), calls)

        tap(0.15f, double = true)
        tap(0.5f, double = true)

        assertEquals(emptyList<Long>(), calls.skips)
        assertEquals(0, calls.playbackToggles)
        feedback("−10초").assertDoesNotExist()
    }
}
