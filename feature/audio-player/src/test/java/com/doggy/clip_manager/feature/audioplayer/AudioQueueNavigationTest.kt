package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.exoplayer.ExoPlayer
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class AudioQueueNavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val first = audio("01_orange_tone.mp3")
    private val clip = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/video/clip.mp4")))
    private val second = audio("02_second_tone.mp3")
    private val third = audio("03_low.m4a")
    private val queue = listOf(first, clip, second, third)
    private val player = testPlayer()

    @After
    fun release() = player.release()

    private val ExoPlayer.playing: OpenRequest.File get() = listOf(first, second, third).first { it.mediaId == currentMediaItem?.mediaId }

    @Test
    fun middleOfQueue_bothButtonsEnabled() {
        rule.setScreen(FakeNavigator(second, queue), player)

        rule.onNodeWithContentDescription("이전 파일").assertIsEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsEnabled()
    }

    @Test
    fun aQueueLoadedBeforeTheScreenListens_stillEnablesBothButtons() {
        val session = FakePlayer(first)
        rule.setContent {
            val snapshot = rememberSnapshot(session)
            remember {
                session.update {
                    setPlaylist(listOf(first, second, third).map { SimpleBasePlayer.MediaItemData.Builder(it.mediaId).setMediaItem(it.mediaItem()).build() })
                    setCurrentMediaItemIndex(1)
                }
            }
            AudioPlayerPane(pausedPane.copy(canPrevious = snapshot.canPrevious, canNext = snapshot.canNext), RecordingControls())
        }

        rule.onNodeWithContentDescription("이전 파일").assertIsEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsEnabled()
    }

    @Test
    fun firstOfQueue_previousDisabledButShown() {
        rule.setScreen(FakeNavigator(first, queue), player)

        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsEnabled()
    }

    @Test
    fun openedWithoutQueue_bothButtonsDisabled() {
        rule.setScreen(FakeNavigator(second), player)

        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsNotEnabled()
        assertEquals(1, player.mediaItemCount)
    }

    @Test
    fun opening_loadsTheSameKindQueueAndPlaysTheOpenedFile() {
        rule.setScreen(FakeNavigator(second, queue), player)
        rule.waitForIdle()

        assertEquals(listOf(first, second, third).map { it.mediaId }, List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId })
        assertEquals(second, player.playing)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun previous_skipsOtherKindsAndMovesTheNavigator() {
        val navigator = FakeNavigator(second, queue)
        rule.setScreen(navigator, player)

        rule.onNodeWithContentDescription("이전 파일").performClick()
        rule.waitForIdle()

        assertEquals(first, navigator.current)
        assertEquals(first, player.playing)
    }

    @Test
    fun theSessionMovingOnItsOwn_movesTheNavigator() {
        val navigator = FakeNavigator(second, queue)
        rule.setScreen(navigator, player)

        rule.runOnIdle { player.seekToNext() }
        assertEquals(third, navigator.current)
        rule.runOnIdle { repeat(2) { player.seekToPrevious() } }

        assertEquals(first, navigator.current)
    }

    @Test
    fun inTheBackground_theNavigatorStillFollowsThePlayer() {
        val navigator = FakeNavigator(second, queue)
        rule.setScreen(navigator, player)
        rule.waitForIdle()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)

        player.seekToNext()

        assertEquals(third, navigator.current)
    }

    @Test
    fun openingAnotherFileOfTheQueue_movesThePlayer() {
        val navigator = FakeNavigator(first, queue)
        rule.setScreen(navigator, player)
        rule.runOnIdle { player.pause() }

        rule.runOnIdle { navigator.openAdjacent(first, 2) }
        rule.waitForIdle()

        assertEquals(third, player.playing)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun openingAFileFromAnotherQueue_replacesThePlaylist() {
        val navigator = FakeNavigator(second, queue)
        rule.setScreen(navigator, player)
        val other = listOf(audio("x.mp3"), audio("y.mp3"))

        rule.runOnIdle { navigator.open(other[1], other) }
        rule.waitForIdle()

        assertEquals(other.map { it.mediaId }, List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId })
        assertEquals(other[1].mediaId, player.currentMediaItem?.mediaId)
    }

    @Test
    fun repeatButton_cyclesThePlayersRepeatMode() {
        rule.setScreen(FakeNavigator(second, queue), player)

        rule.onNodeWithContentDescription("반복 안 함").performClick()
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        rule.onNodeWithContentDescription("전체 반복").performClick()
        assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
        rule.onNodeWithContentDescription("한 곡 반복").performClick()

        assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
        rule.onNodeWithContentDescription("반복 안 함").assertExists()
    }

    @Test
    fun shuffleOn_theLastFileGetsANextFromTheShuffledOrder() {
        rule.setScreen(FakeNavigator(third, queue), player)
        rule.onNodeWithContentDescription("다음 파일").assertIsNotEnabled()

        rule.onNodeWithContentDescription("셔플").assertIsOff().performClick()

        rule.onNodeWithContentDescription("셔플").assertIsOn()
        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()
        rule.onNodeWithContentDescription("다음 파일").assertIsEnabled()
    }

    @Test
    fun shuffleOnAfterNext_previousStaysEnabledAndReturnsToTheEarlierFile() {
        rule.setScreen(FakeNavigator(first, queue), player)
        rule.onNodeWithContentDescription("다음 파일").performClick()

        rule.onNodeWithContentDescription("셔플").performClick()
        rule.onNodeWithContentDescription("이전 파일").assertIsEnabled().performClick()
        rule.waitForIdle()

        assertEquals(first, player.playing)
        rule.onNodeWithContentDescription("이전 파일").assertIsNotEnabled()
    }

    @Test
    fun pickingTheFileShuffleWouldPlayLast_stillPlaysEveryOtherFileAfterIt() {
        val navigator = FakeNavigator(first, queue)
        rule.setScreen(navigator, player)
        rule.onNodeWithContentDescription("셔플").performClick()
        val shuffledLast = rule.runOnIdle { listOf(first, second, third)[player.currentTimeline.getLastWindowIndex(true)] }

        rule.runOnIdle { navigator.open(shuffledLast, queue) }
        rule.waitForIdle()
        val played = listOf(player.playing) + List(2) { rule.runOnIdle { player.seekToNext() }.let { player.playing } }

        assertEquals(shuffledLast, played.first())
        assertEquals(setOf(first, second, third), played.toSet())
    }

    @Test
    fun speedChosenOnScreen_carriesToTheNextFile() {
        rule.setScreen(FakeNavigator(second, queue), player)

        rule.onNodeWithContentDescription("재생 속도").performClick()
        rule.onNodeWithText("1.5x").performClick()
        rule.onNodeWithContentDescription("다음 파일").performClick()
        rule.waitForIdle()

        assertEquals(1.5f, player.playbackParameters.speed)
        rule.onNodeWithText("1.5x").assertExists()
    }
}
