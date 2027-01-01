package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerFileInfoTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player by lazy { ShownPlayer(rule) }

    private object NameOnlyEditor : FileInfoEditor {
        @Composable
        override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) {
            TextButton(onClick = onDismiss) { Text("$kind ${File(path).name}") }
        }
    }

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    @Test
    fun theMenu_opensTheEditorForTheVideoThatPlays_andPlaybackGoesOn() {
        player.infoEditor = NameOnlyEditor
        player.show(temp.newFile("clip.mp4"))

        player.chooseInMenu("태그, 배우, 투표 편집")

        assertTrue(player.shows("VIDEO clip.mp4"))
        assertTrue(ShadowTrackPlayer.playing)
        player.press("VIDEO clip.mp4")
        assertFalse(player.shows("VIDEO clip.mp4"))
    }

    @Test
    fun theEditorKeepsItsVideo_whenPlaybackMovesOnToTheNextPart() {
        val clip = temp.newFile("clip.mp4")
        val next = temp.newFile("next.mp4")
        runBlocking { player.fixture.merge(clip, next) }
        player.infoEditor = NameOnlyEditor
        player.show(clip)
        player.await { player.lengthMs == 14_000L }
        player.chooseInMenu("태그, 배우, 투표 편집")

        player.playToTheEnd()
        player.awaitPlaying(next)

        assertTrue(player.shows("VIDEO clip.mp4"))
    }

    @Test
    fun withoutAnEditorInTheApp_theMenuDoesNotOfferOne() {
        player.show(temp.newFile("clip.mp4"))

        player.tap(Desc.MORE)

        assertFalse(player.shows("태그, 배우, 투표 편집"))
        assertTrue(player.shows("구간 반복"))
    }
}
