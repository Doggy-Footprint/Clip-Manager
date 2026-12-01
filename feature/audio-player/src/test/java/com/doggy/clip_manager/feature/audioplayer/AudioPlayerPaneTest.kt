package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
class AudioPlayerPaneTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun paused_playButtonToggles() {
        val controls = RecordingControls()
        rule.setPane(pausedPane, controls)

        rule.onNodeWithContentDescription("재생").assertIsEnabled().performClick()

        assertEquals(1, controls.toggles)
    }

    @Test
    fun playing_showsPause() {
        rule.setPane(pausedPane.copy(playback = PlaybackState.Playing(185_000)))

        rule.onNodeWithContentDescription("일시정지").assertIsEnabled()
    }

    @Test
    fun error_showsOpenFailedAndDisablesPlay() {
        rule.setPane(pausedPane.copy(playback = PlaybackState.Error))

        rule.onNodeWithText("파일을 열 수 없습니다").assertExists()
        rule.onNodeWithContentDescription("재생").assertIsNotEnabled()
    }

    @Test
    fun noTags_titleFallsBackToTheFileNameWithoutByline() {
        rule.setPane(pausedPane)

        rule.onNodeWithText("02_second_tone.mp3").assertExists()
        rule.onNodeWithText("·", substring = true).assertDoesNotExist()
    }

    @Test
    fun tags_showTitleArtistAndAlbum() {
        rule.setPane(pausedPane.copy(tags = AudioTags(title = "Orange Tone", artist = "Clip", album = "Fixtures")))

        rule.onNodeWithText("Orange Tone").assertExists()
        rule.onNodeWithText("Clip · Fixtures").assertExists()
        rule.onNodeWithText("02_second_tone.mp3").assertDoesNotExist()
    }

    @Test
    fun artistOnly_bylineHasNoSeparator() {
        rule.setPane(pausedPane.copy(tags = AudioTags(artist = "Clip")))

        rule.onNodeWithText("Clip").assertExists()
        rule.onNodeWithText("02_second_tone.mp3").assertExists()
    }

    @Test
    fun noArtwork_showsTheMusicIconInstead() {
        rule.setPane(pausedPane)

        rule.onNodeWithContentDescription("앨범 아트").assertDoesNotExist()
    }

    @Test
    fun embeddedArtwork_isShown() {
        rule.setPane(pausedPane.copy(tags = AudioTags(artwork = ImageBitmap(8, 8))))

        rule.onNodeWithContentDescription("앨범 아트").assertExists()
    }
}
