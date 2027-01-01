package com.doggy.clip_manager.feature.audioplayer

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.Player
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class AudioViewerTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val bed = AudioTestBed()
    private val processes = mutableListOf<AudioPlayback>()
    private val tone = audio("tone.mp3")
    private val navigator = FakeNavigator(tone, listOf(audio("intro.mp3"), tone, audio("next.mp3")))
    private val player: Player get() = checkNotNull(processes.last().player)

    @After
    fun end() = processes.forEach(AudioPlayback::close)

    private fun startProcess(): AudioViewer = bed.viewer(bed.playback { testPlayer() }.also { processes += it })

    @Test
    fun closingTheViewer_endsPlaybackAndLetsTheServiceGo() {
        val viewer = startProcess()
        rule.setContent { PlayerHost(navigator, viewer) }
        rule.waitForIdle()
        val player = player
        assertEquals(3, player.mediaItemCount)
        assertEquals(
            AudioPlaybackService::class.java.name,
            shadowOf(appContext as Application).nextStartedService.component?.className,
        )

        rule.runOnIdle { navigator.closeOverlay() }
        rule.waitForIdle()

        assertNull(processes.last().player)
        assertNull(processes.last().state.value)
        assertEquals(0, player.mediaItemCount)
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    @Test
    fun recreatingTheActivity_keepsTheSamePlaybackGoing() {
        val viewer = startProcess()
        rule.setContent { PlayerHost(navigator, viewer) }
        rule.waitForIdle()
        val player = player
        rule.runOnIdle {
            player.setPlaybackSpeed(1.5f)
            player.seekTo(30_000)
        }

        rule.activityRule.scenario.recreate()
        rule.activityRule.scenario.onActivity { it.setContent { PlayerHost(navigator, viewer) } }
        rule.waitForIdle()

        assertSame(player, this.player)
        assertEquals(3, player.mediaItemCount)
        assertEquals(tone.mediaId, player.currentMediaItem?.mediaId)
        assertEquals(30_000L, player.currentPosition)
        assertTrue(player.playWhenReady)
        rule.onNodeWithText("1.5x").assertExists()
    }

    @Test
    fun restoredAfterTheProcessDied_resumesWherePausedWithTheSameSpeedAndModes() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            val viewer = remember { startProcess() }
            PlayerHost(navigator, viewer)
        }
        rule.waitForIdle()
        rule.runOnIdle {
            player.setPlaybackSpeed(1.5f)
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.shuffleModeEnabled = true
            player.seekTo(30_000)
            player.pause()
        }

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()

        assertEquals(2, processes.size)
        assertEquals(3, player.mediaItemCount)
        assertEquals(tone.mediaId, player.currentMediaItem?.mediaId)
        assertEquals(30_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
        assertEquals(1.5f, player.playbackParameters.speed)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertTrue(player.shuffleModeEnabled)
        rule.onNodeWithText("1.5x").assertExists()
    }
}
