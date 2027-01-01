package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test
    fun shuffleOn_reportsOn() {
        rule.setPane(pausedPane.copy(shuffle = true))
        rule.onNodeWithContentDescription("셔플").assertIsOn()
    }

    @Test
    fun shuffleOff_reportsOff() {
        rule.setPane(pausedPane.copy(shuffle = false))
        rule.onNodeWithContentDescription("셔플").assertIsOff()
    }

    @Test
    fun repeat_reportsOnUnlessItIsOff() {
        rule.setPane(pausedPane.copy(repeat = RepeatMode.ALL))
        rule.onNodeWithContentDescription("전체 반복").assertIsOn()
    }

    @Test
    fun repeatOff_reportsOff() {
        rule.setPane(pausedPane.copy(repeat = RepeatMode.OFF))
        rule.onNodeWithContentDescription("반복 안 함").assertIsOff()
    }

    @Test
    fun shuffleOn_fillsAContainerBehindTheIcon() {
        rule.setPane(pausedPane.copy(shuffle = true))
        assertNotEquals(surface(), besideTheIcon("셔플"))
    }

    @Test
    fun repeatOn_fillsAContainerBehindTheIcon() {
        rule.setPane(pausedPane.copy(repeat = RepeatMode.ALL))
        assertNotEquals(surface(), besideTheIcon("전체 반복"))
    }

    @Test
    fun togglesOff_leaveThePlainSurfaceBehindTheIcon() {
        rule.setPane(pausedPane.copy(shuffle = false, repeat = RepeatMode.OFF))
        assertEquals(surface(), besideTheIcon("셔플"))
        assertEquals(surface(), besideTheIcon("반복 안 함"))
    }

    @Test
    @Config(qualifiers = "w340dp-h800dp-420dpi")
    fun narrowPane_keepsTheTogglesRound() {
        rule.setPane(pausedPane.copy(shuffle = true, repeat = RepeatMode.ALL))
        rule.onNodeWithContentDescription("셔플").assertWidthIsEqualTo(40.dp)
        rule.onNodeWithContentDescription("전체 반복").assertWidthIsEqualTo(40.dp)
    }

    private fun surface() = screen().getPixel(1, 1)

    private fun besideTheIcon(description: String): Int {
        val center = rule.onNodeWithContentDescription(description).fetchSemanticsNode().boundsInWindow.center
        return screen().getPixel(center.x.toInt() + 15, center.y.toInt())
    }

    private fun screen(): Bitmap {
        val root = rule.activity.window.decorView
        val screen = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { root.draw(Canvas(screen)) }
        return screen
    }
}
