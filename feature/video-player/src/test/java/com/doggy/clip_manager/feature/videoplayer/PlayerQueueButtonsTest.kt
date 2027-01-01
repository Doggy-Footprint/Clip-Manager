package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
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
class PlayerQueueButtonsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun noNeighbors_bothDisabledButShownAndClicksIgnored() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(hasPrevious = false, hasNext = false), calls)

        rule.onNode(desc(Desc.PREVIOUS)).assertIsNotEnabled().performClick()
        rule.onNode(desc(Desc.NEXT)).assertIsNotEnabled().performClick()

        assertEquals(0, calls.previous)
        assertEquals(0, calls.next)
    }

    @Test
    fun firstOfQueue_nextEnabledAndMovesOnce() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(hasPrevious = false, hasNext = true), calls)

        rule.onNode(desc(Desc.PREVIOUS)).assertIsNotEnabled()
        rule.onNode(desc(Desc.NEXT)).assertIsEnabled().performClick()

        assertEquals(0, calls.previous)
        assertEquals(1, calls.next)
    }

    @Test
    fun lastOfQueue_previousEnabledAndMovesOnce() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState.copy(hasPrevious = true, hasNext = false), calls)

        rule.onNode(desc(Desc.PREVIOUS)).assertIsEnabled().performClick()
        rule.onNode(desc(Desc.NEXT)).assertIsNotEnabled()

        assertEquals(1, calls.previous)
        assertEquals(0, calls.next)
    }
}
