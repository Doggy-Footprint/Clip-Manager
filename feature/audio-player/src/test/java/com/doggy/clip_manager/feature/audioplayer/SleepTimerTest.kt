package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import kotlinx.coroutines.runBlocking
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
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-160dpi")
class SleepTimerTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val first = audio("first.mp3")
    private val second = audio("second.mp3")
    private val queue = listOf(first, second)
    private val navigator = FakeNavigator(first, queue)
    private val bed = AudioTestBed()
    private val player = FakePlayer(durationMs = 10 * 3_600_000)
    private var pausesAtEndOfTrack = false
    private val playback = bed.engine { AudioEngine(player) { pausesAtEndOfTrack = it } }

    @After
    fun end() = playback.close()

    private fun show() {
        bed.identified(first)
        val viewer = bed.viewer(playback)
        rule.setContent { PlayerHost(navigator, viewer, MiniPlayer(playback)) }
        rule.waitForIdle()
    }

    private fun choose(label: String) {
        rule.onNodeWithContentDescription("취침 타이머", substring = true).performClick()
        rule.onNodeWithText(label).performClick()
        rule.waitForIdle()
    }

    private fun pass(minutes: Long) {
        rule.runOnIdle { ShadowLooper.idleMainLooper(minutes, TimeUnit.MINUTES) }
        rule.waitForIdle()
    }

    private fun assertOff() {
        assertNull(playback.sleepTimer.sleep.value)
        rule.onNodeWithContentDescription("취침 타이머").assertExists()
    }

    private fun savedPosition() = runBlocking { bed.recents.latest(first.mediaId, null)?.lastPositionMs }

    @Test
    fun afterTheChosenMinutes_playbackPausesAndThePositionIsSaved() {
        show()
        choose("15분")
        rule.runOnIdle { player.reach(600_000) }

        pass(minutes = 14)
        assertTrue(player.isPlaying)
        pass(minutes = 1)

        assertFalse(player.isPlaying)
        assertEquals(600_000L, savedPosition())
        assertOff()
    }

    @Test
    fun whileItRuns_theButtonShowsTheTimeLeft() {
        show()

        choose("30분")
        pass(minutes = 10)

        rule.onNodeWithText("20:00").assertExists()
        rule.onNodeWithContentDescription("취침 타이머, 20:00 남음").assertExists()
    }

    @Test
    fun choosingAgain_replacesTheEarlierTime() {
        show()
        choose("15분")

        choose("45분")
        pass(minutes = 44)
        assertTrue(player.isPlaying)
        pass(minutes = 1)

        assertFalse(player.isPlaying)
    }

    @Test
    fun turningItOff_keepsPlaying() {
        show()
        choose("15분")

        choose("끄기")
        pass(minutes = 20)

        assertTrue(player.isPlaying)
        assertOff()
    }

    @Test
    fun theTimer_outlivesTheScreen() {
        show()
        choose("15분")

        rule.onNodeWithContentDescription("최소화").performClick()
        pass(minutes = 15)

        assertFalse(player.isPlaying)
    }

    @Test
    fun theTimer_goesOnWithTheNextTrackAndAPickedOne() {
        show()
        choose("15분")

        rule.runOnIdle { player.finishTrack() }
        rule.runOnIdle { playback.show(queue, first) }
        pass(minutes = 14)
        assertTrue(player.isPlaying)
        pass(minutes = 1)

        assertFalse(player.isPlaying)
    }

    @Test
    fun pausingByHand_cancelsIt() {
        show()
        choose("15분")

        rule.onNodeWithContentDescription("일시정지").performClick()
        rule.waitForIdle()
        assertOff()
        rule.onNodeWithContentDescription("재생").performClick()
        pass(minutes = 20)

        assertTrue(player.isPlaying)
    }

    @Test
    fun aShortInterruption_keepsItRunning() {
        show()
        choose("15분")

        rule.runOnIdle { player.update { setPlaybackSuppressionReason(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) } }
        rule.runOnIdle { player.update { setPlaybackSuppressionReason(Player.PLAYBACK_SUPPRESSION_REASON_NONE) } }
        assertTrue(player.isPlaying)
        pass(minutes = 15)

        assertFalse(player.isPlaying)
    }

    @Test
    fun closingThePlayer_cancelsIt() {
        show()
        choose("15분")

        rule.runOnIdle { navigator.closeOverlay() }
        rule.waitForIdle()

        assertNull(playback.sleepTimer.sleep.value)
    }

    @Test
    fun endOfTheTrack_showsTheTimeLeftAtTheChosenSpeed() {
        show()
        choose("이 트랙이 끝나면")
        assertTrue(pausesAtEndOfTrack)
        rule.runOnIdle {
            player.reach(3_600_000)
            player.setPlaybackSpeed(2f)
        }
        rule.waitForIdle()

        rule.onNodeWithContentDescription("취침 타이머, 04:30:00 남음").assertExists()
    }

    @Test
    fun endOfTheTrack_isOverOnceThePlayerPausedThere() {
        show()
        choose("이 트랙이 끝나면")

        rule.runOnIdle {
            player.update { setPlayWhenReady(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) }
        }
        rule.waitForIdle()

        assertFalse(pausesAtEndOfTrack)
        assertOff()
    }

    @Test
    fun choosingMinutesAfterTheEndOfTheTrack_letsTheTrackRunOn() {
        show()
        choose("이 트랙이 끝나면")

        choose("15분")

        assertFalse(pausesAtEndOfTrack)
    }

    @Test
    fun theRealPlayer_isToldToPauseAtTheEndOfTheTrack() {
        val exo = testPlayer()
        val playing = bed.playback(exo)
        playing.show(queue, first)

        playing.sleepTimer.startAtTheEndOfTheTrack()
        assertTrue(exo.pauseAtEndOfMediaItems)
        playing.sleepTimer.cancel()

        assertFalse(exo.pauseAtEndOfMediaItems)
        playing.close()
    }

    @Test
    fun withoutATrack_thereIsNoButton() {
        rule.setPane(pausedPane)

        rule.onNodeWithContentDescription("취침 타이머").assertDoesNotExist()
    }
}
