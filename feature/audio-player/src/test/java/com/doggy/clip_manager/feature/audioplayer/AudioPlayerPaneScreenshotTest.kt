package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class AudioPlayerPaneScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val tagged = pausedPane.copy(
        tags = AudioTags(title = "Orange Tone", artist = "Clip Manager", album = "Fixtures"),
        canPrevious = true,
        canNext = true,
        repeat = RepeatMode.ALL,
        shuffle = true,
        speed = 1.5f,
    )

    @Test
    fun tablet_pausedInAQueue_showsTagsRepeatShuffleAndSpeed() {
        capture("S1_tablet_taggedPausedInAQueue", tagged)
    }

    @Test
    fun tablet_unreadableFile_fallsBackToTheFileName() {
        capture("S2_tablet_unreadableFile", pausedPane.copy(playback = PlaybackState.Error, positionMs = 0))
    }

    @Test
    fun tablet_shuffleAndRepeatOff_showPlainIcons() {
        capture("S4_tablet_shuffleAndRepeatOff", tagged.copy(repeat = RepeatMode.OFF, shuffle = false))
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-420dpi")
    fun phoneLandscape_artworkShrinksToFit() {
        capture("S3_phoneLandscape_artworkShrinks", tagged.copy(playback = PlaybackState.Playing(185_000)))
    }

    private fun capture(name: String, state: AudioPaneState) {
        rule.setPane(state)
        rule.onRoot().captureRoboImage("src/test/screenshots/AudioPlayerPane_$name.png")
    }
}
