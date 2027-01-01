package com.doggy.clip_manager.feature.videoplayer

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import org.junit.Assert.assertFalse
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
class PlayerKeepScreenOnTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun View.keepsScreenOn(): Boolean =
        keepScreenOn || (this is ViewGroup && (0 until childCount).any { getChildAt(it).keepsScreenOn() })

    private fun screenKeptOn(): Boolean = rule.activity.window.decorView.keepsScreenOn()

    @Test
    fun screenStaysOnOnlyWhilePlaying() {
        var state by mutableStateOf(harnessBaseState.copy(isPlaying = false))
        var shown by mutableStateOf(true)
        rule.setContent {
            if (shown) {
                PlayerPaneLayout(
                    uiState = state,
                    onToggleControls = {},
                    onTogglePlayback = {},
                    onSkip = {},
                    onSeekChange = {},
                    onSeekFinished = {},
                    videoContent = { Box(it) },
                )
            }
        }
        assertFalse("paused", screenKeptOn())

        state = state.copy(isPlaying = true)
        rule.waitForIdle()
        assertTrue("playing", screenKeptOn())

        state = state.copy(isPlaying = false)
        rule.waitForIdle()
        assertFalse("paused again", screenKeptOn())

        state = state.copy(isPlaying = true)
        rule.waitForIdle()
        shown = false
        rule.waitForIdle()
        assertFalse("player closed while playing", screenKeptOn())
    }
}
