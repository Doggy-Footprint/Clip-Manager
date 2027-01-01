package com.doggy.clip_manager.feature.videoplayer

import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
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
class PlayerSwipeGesturesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val audio: AudioManager get() = rule.activity.getSystemService(AudioManager::class.java)

    private fun musicVolume() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    private fun verticalSwipe(xFraction: Float, fromYFraction: Float, toYFraction: Float) {
        rule.onRoot().performTouchInput {
            swipe(Offset(width * xFraction, height * fromYFraction), Offset(width * xFraction, height * toYFraction))
        }
    }

    private fun overlay(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)

    @Test
    fun horizontalDrag_showsTheTargetLiveAndSeeksOnlyOnRelease() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        rule.onRoot().performTouchInput {
            down(Offset(width * 0.3f, centerY))
            moveBy(Offset(40f, 0f))
            moveBy(Offset(width * 0.1f, 0f))
        }

        overlay("+0:09 (1:14)").assertExists()
        assertEquals(emptyList<Long>(), calls.sought)

        rule.onRoot().performTouchInput { up() }

        assertEquals(listOf(74_000L), calls.sought)
        assertEquals(0, calls.controlToggles)
        assertEquals(emptyList<Long>(), calls.skips)
        overlay("+0:09 (1:14)").assertExists()
        rule.mainClock.advanceTimeBy(SEEK_FEEDBACK_MS + 100)
        overlay("+0:09 (1:14)").assertDoesNotExist()
    }

    @Test
    fun horizontalDragLeft_isClampedToTheStart() {
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        rule.onRoot().performTouchInput {
            swipe(Offset(width * 0.95f, centerY), Offset(width * 0.05f, centerY))
        }

        assertEquals(listOf(0L), calls.sought)
    }

    @Test
    fun verticalDragOnRightHalf_changesMediaVolume() {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val calls = Calls()
        rule.setPlayer(harnessBaseState, calls)

        verticalSwipe(xFraction = 0.8f, fromYFraction = 0.95f, toYFraction = 0.05f)

        assertEquals(max, musicVolume())
        overlay("볼륨 100%").assertExists()

        verticalSwipe(xFraction = 0.8f, fromYFraction = 0.05f, toYFraction = 0.95f)
        verticalSwipe(xFraction = 0.8f, fromYFraction = 0.05f, toYFraction = 0.95f)

        assertEquals(0, musicVolume())
        overlay("볼륨 0%").assertExists()
        assertEquals(emptyList<Long>(), calls.sought)
        assertEquals(0, calls.controlToggles)
    }

    @Test
    @Config(shadows = [ShadowSafeVolumeAudioManager::class])
    fun volumeTheSystemRefuses_showsTheVolumeItKept() {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        rule.setPlayer(harnessBaseState, Calls())

        verticalSwipe(xFraction = 0.8f, fromYFraction = 0.95f, toYFraction = 0.05f)

        assertEquals(ShadowSafeVolumeAudioManager.SAFE_VOLUME, musicVolume())
        overlay("볼륨 ${ShadowSafeVolumeAudioManager.SAFE_VOLUME * 100 / max}%").assertExists()
    }

    @Test
    fun verticalDragOnUnopenedFile_leavesVolumeAlone() {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0)
        rule.setPlayer(harnessBaseState.copy(opened = false), Calls())

        verticalSwipe(xFraction = 0.8f, fromYFraction = 0.95f, toYFraction = 0.05f)

        assertEquals(7, musicVolume())
    }

    @Test
    fun verticalDragOnLeftHalf_brightensThisWindowAndRestoresItOnDispose() {
        var shown by mutableStateOf(true)
        rule.setContent {
            if (shown) {
                PlayerPaneLayout(
                    uiState = harnessBaseState,
                    onToggleControls = {},
                    onTogglePlayback = {},
                    onSkip = {},
                    onSeekChange = {},
                    onSeekFinished = {},
                    videoContent = { Box(it) },
                )
            }
        }
        val volumeBefore = musicVolume()

        verticalSwipe(xFraction = 0.2f, fromYFraction = 0.95f, toYFraction = 0.05f)

        assertEquals(1f, rule.activity.window.attributes.screenBrightness)
        overlay("밝기 100%").assertExists()
        assertEquals(volumeBefore, musicVolume())

        shown = false
        rule.waitForIdle()

        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, rule.activity.window.attributes.screenBrightness)
    }
}
