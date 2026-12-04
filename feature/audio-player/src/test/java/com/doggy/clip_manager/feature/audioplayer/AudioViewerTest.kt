package com.doggy.clip_manager.feature.audioplayer

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.Player
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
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

    private val viewer = AudioViewer(SourceReader(appContext, ArchiveRepository()))
    private val tone = audio("tone.mp3")
    private val navigator = FakeNavigator(tone, listOf(audio("intro.mp3"), tone, audio("next.mp3")))

    @After
    fun end() {
        NowPlaying.player?.let(NowPlaying::end)
    }

    @Composable
    private fun Viewer(open: Boolean = true) {
        ClipTheme(dynamicColor = false) {
            CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                if (open) viewer.Content(navigator.openState.current, Modifier)
            }
        }
    }

    @Test
    fun closingTheViewer_endsPlaybackAndLetsTheServiceGo() {
        var open by mutableStateOf(true)
        rule.setContent { Viewer(open) }
        rule.waitForIdle()
        val player = checkNotNull(NowPlaying.player)
        assertEquals(3, player.mediaItemCount)
        assertEquals(
            AudioPlaybackService::class.java.name,
            shadowOf(appContext as Application).nextStartedService.component?.className,
        )

        open = false
        rule.waitForIdle()

        assertNull(NowPlaying.player)
        assertEquals(0, player.mediaItemCount)
        assertEquals(Player.STATE_IDLE, player.playbackState)
    }

    @Test
    fun recreatingTheActivity_keepsTheSamePlaybackGoing() {
        rule.setContent { Viewer() }
        rule.waitForIdle()
        val player = checkNotNull(NowPlaying.player)
        rule.runOnIdle {
            player.setPlaybackSpeed(1.5f)
            player.seekTo(30_000)
        }

        rule.activityRule.scenario.recreate()
        rule.activityRule.scenario.onActivity { it.setContent { Viewer() } }
        rule.waitForIdle()

        assertSame(player, NowPlaying.player)
        assertEquals(3, player.mediaItemCount)
        assertEquals(tone.mediaId, player.currentMediaItem?.mediaId)
        assertEquals(30_000L, player.currentPosition)
        assertTrue(player.playWhenReady)
        rule.onNodeWithText("1.5x").assertExists()
    }

    @Test
    fun restoredAfterTheProcessDied_resumesWherePausedWithTheSameSpeedAndModes() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Viewer() }
        rule.waitForIdle()
        rule.runOnIdle {
            val player = checkNotNull(NowPlaying.player)
            player.setPlaybackSpeed(1.5f)
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.shuffleModeEnabled = true
            player.seekTo(30_000)
            player.pause()
        }

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()

        val player = checkNotNull(NowPlaying.player)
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
