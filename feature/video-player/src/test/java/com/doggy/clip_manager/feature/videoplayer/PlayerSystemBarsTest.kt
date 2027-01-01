package com.doggy.clip_manager.feature.videoplayer

import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerSystemBarsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun visibleBars(): List<Boolean> {
        val insets = checkNotNull(rule.activity.window.decorView.rootWindowInsets)
        return listOf(insets.isVisible(WindowInsets.Type.statusBars()), insets.isVisible(WindowInsets.Type.navigationBars()))
    }

    private val shown = listOf(true, true)
    private val hidden = listOf(false, false)

    @Test
    fun fullscreenHidesBarsUntilSwipedAndExitRestoresThem() {
        var fullscreen by mutableStateOf(false)
        rule.setContent { HideSystemBars(hidden = fullscreen) }
        assertEquals("windowed", shown, visibleBars())

        fullscreen = true
        rule.waitForIdle()
        assertEquals("fullscreen", hidden, visibleBars())
        assertEquals(
            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE,
            checkNotNull(rule.activity.window.insetsController).systemBarsBehavior,
        )

        fullscreen = false
        rule.waitForIdle()
        assertEquals("exited fullscreen", shown, visibleBars())
    }

    @Test
    fun leavingThePlayerInFullscreenRestoresBars() {
        var playerShown by mutableStateOf(true)
        rule.setContent { if (playerShown) HideSystemBars(hidden = true) }
        assertEquals("fullscreen", hidden, visibleBars())

        playerShown = false
        rule.waitForIdle()
        assertEquals("player disposed", shown, visibleBars())
    }
}
