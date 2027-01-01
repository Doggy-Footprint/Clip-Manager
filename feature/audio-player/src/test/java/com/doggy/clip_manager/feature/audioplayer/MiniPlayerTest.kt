package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-160dpi")
class MiniPlayerTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val tone = audio("tone.mp3")
    private val queue = listOf(tone, audio("next.mp3"))
    private val navigator = FakeNavigator(tone, queue)
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private val playback = bed.playback(player)

    @After
    fun end() = playback.close()

    private fun show() {
        val viewer = bed.viewer(playback)
        val miniPlayer = MiniPlayer(playback)
        rule.setContent { PlayerHost(navigator, viewer, miniPlayer) }
        rule.waitForIdle()
    }

    private fun showMinimized() {
        show()
        rule.onNodeWithContentDescription("최소화").performClick()
        rule.waitForIdle()
    }

    private fun other(name: String) = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/$name")))

    @Test
    fun whileThePlayerIsOpen_thereIsNoBar() {
        show()

        rule.onNodeWithContentDescription("닫기").assertDoesNotExist()
    }

    @Test
    fun minimizing_keepsPlayingAndShowsABarWithTheTitle() {
        showMinimized()

        rule.onNodeWithTag(SEEK_SLIDER_TAG).assertDoesNotExist()
        rule.onNodeWithText("tone.mp3").assertExists()
        assertTrue(player.isPlaying)
    }

    @Test
    fun tappingTheBar_returnsToTheSamePlaybackInItsQueue() {
        showMinimized()
        rule.runOnIdle { player.reach(60_000) }

        rule.onNodeWithText("tone.mp3").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag(SEEK_SLIDER_TAG).assertExists()
        rule.onNodeWithContentDescription("닫기").assertDoesNotExist()
        assertEquals(queue[1], navigator.adjacent(tone, 1))
        assertEquals(60_000L, player.currentPosition)
        assertTrue(player.isPlaying)
    }

    @Test
    fun theBar_followsToTheNextFile() {
        showMinimized()

        rule.runOnIdle { player.finishTrack() }

        rule.onNodeWithText("next.mp3").assertExists()
    }

    @Test
    fun pausingFromTheBar_pausesAndOffersPlay() {
        showMinimized()

        rule.onNodeWithContentDescription("일시정지").performClick()

        assertFalse(player.isPlaying)
        rule.onNodeWithContentDescription("재생").performClick()
        assertTrue(player.isPlaying)
    }

    @Test
    fun closingTheBar_stopsPlayback() {
        showMinimized()

        rule.onNodeWithContentDescription("닫기").performClick()
        rule.waitForIdle()

        assertNull(playback.state.value)
        assertEquals(Player.STATE_IDLE, player.playbackState)
        rule.onNodeWithText("tone.mp3").assertDoesNotExist()
    }

    @Test
    fun closingThePlayer_stopsInsteadOfLeavingABar() {
        show()

        rule.runOnIdle { navigator.closeOverlay() }
        rule.waitForIdle()

        assertNull(playback.state.value)
        rule.onNodeWithContentDescription("닫기").assertDoesNotExist()
    }

    @Test
    fun openingAnImageOverThePlayer_keepsPlayingInTheBar() {
        show()

        rule.runOnIdle { navigator.open(other("photo.jpg")) }
        rule.waitForIdle()

        rule.onNodeWithText("tone.mp3").assertExists()
        assertTrue(player.isPlaying)
    }

    @Test
    fun openingAVideo_pausesTheAudioAndKeepsTheBar() {
        showMinimized()

        rule.runOnIdle { navigator.open(other("clip.mp4")) }
        rule.waitForIdle()

        rule.onNodeWithText("tone.mp3").assertExists()
        assertFalse(player.isPlaying)
    }

    @Test
    fun minimizingOverAVideo_leavesNoVideoToPlayOverTheAudio() {
        val overVideo = FakeNavigator(other("clip.mp4")).apply { open(tone, queue) }
        val viewer = bed.viewer(playback)
        rule.setContent { PlayerHost(overVideo, viewer, MiniPlayer(playback)) }

        rule.onNodeWithContentDescription("최소화").performClick()
        rule.waitForIdle()

        assertNull(overVideo.openState.current)
        assertTrue(player.isPlaying)
    }

    @Test
    fun aFullscreenViewer_hidesTheBar() {
        showMinimized()

        rule.runOnIdle { navigator.setFullscreen(true) }

        rule.onNodeWithText("tone.mp3").assertDoesNotExist()
    }

    @Test
    fun draggingTheBar_movesItOutOfTheWayAndKeepsItOnScreen() {
        showMinimized()
        val before = rule.onNodeWithText("tone.mp3").getUnclippedBoundsInRoot()

        rule.onNodeWithText("tone.mp3").performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, -100f)) }
            up()
        }

        val after = rule.onNodeWithText("tone.mp3").getUnclippedBoundsInRoot()
        assertTrue("$before to $after", after.top < before.top - 300.dp && after.top >= 0.dp)
        assertTrue(navigator.openState.current == null)
    }

    @Test
    fun theBarButtons_areLargeEnoughToTouch() {
        showMinimized()

        rule.onNodeWithContentDescription("닫기").assertExists()
        rule.onNodeWithText("tone.mp3").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun aNarrowBar_leavesTheSkipsOut() {
        showMinimized()

        rule.onNodeWithContentDescription("다음 파일").assertDoesNotExist()
        rule.onNodeWithContentDescription("이전 파일").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-160dpi")
    fun aWideBar_skipsToTheNextFileAndBack() {
        showMinimized()
        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()

        rule.onNodeWithContentDescription("다음 파일").performClick()
        rule.onNodeWithText("next.mp3").assertExists()
        rule.onNodeWithContentDescription("다음 파일").assertIsNotEnabled()
        rule.onNodeWithContentDescription("이전 파일").performClick()

        rule.onNodeWithText("tone.mp3").assertExists()
    }
}
