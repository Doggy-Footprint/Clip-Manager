package com.doggy.clip_manager.feature.audioplayer

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.Player
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun closingTheViewer_endsPlaybackAndLetsTheServiceGo() {
        val tone = audio("tone.mp3")
        val navigator = FakeNavigator(tone, listOf(tone, audio("next.mp3")))
        var open by mutableStateOf(true)
        rule.setContent {
            ClipTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
                    if (open) viewer.Content(navigator.openState.current, Modifier)
                }
            }
        }
        rule.waitForIdle()
        val player = checkNotNull(NowPlaying.player)
        assertEquals(2, player.mediaItemCount)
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
}
