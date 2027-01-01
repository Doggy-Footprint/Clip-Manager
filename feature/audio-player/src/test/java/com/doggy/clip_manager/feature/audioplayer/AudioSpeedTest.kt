package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
class AudioSpeedTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun speedLabel_dropsTrailingZeros() {
        assertEquals(listOf("0.5", "0.75", "1", "1.25", "1.5", "2"), PLAYBACK_SPEEDS.map(::speedLabel))
    }

    @Test
    fun speedButton_showsTheCurrentSpeed() {
        rule.setPane(pausedPane.copy(speed = 1.25f))

        rule.onNodeWithText("1.25x").assertExists()
    }

    @Test
    fun speedMenu_offersHalfToDoubleAndSelects() {
        val controls = RecordingControls()
        rule.setPane(pausedPane, controls)

        rule.onNodeWithContentDescription("재생 속도").performClick()
        listOf("0.5x", "0.75x", "1.25x", "1.5x", "2x").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("2x").performClick()

        assertEquals(listOf(2f), controls.speeds)
        rule.onNodeWithText("0.5x").assertDoesNotExist()
    }
}
