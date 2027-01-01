package com.doggy.clip_manager.feature.videoplayer

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioManager
import org.robolectric.shadows.ShadowToast
import java.io.File

private const val REFUSED = "통화 중이거나 다른 앱이 소리를 쓰고 있어 재생하지 않았습니다"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi", shadows = [ShadowTrackPlayer::class])
class PlayerSoundFocusTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val fixture = PlayerFixture()
    private val player by lazy { ShownPlayer(rule, fixture) }
    private val system: ShadowAudioManager get() = shadowOf(rule.activity.getSystemService(AudioManager::class.java))
    private val claimed: AudioFocusRequest? get() = system.lastAudioFocusRequest?.audioFocusRequest
    private val givenBack: AudioFocusRequest? get() = system.lastAbandonedAudioFocusRequest

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun video(name: String = "clip.mp4", silent: Boolean = false): File {
        if (silent) ShadowTrackPlayer.silent += name
        return temp.newFile(name)
    }

    private fun systemSays(change: Int) {
        val request = checkNotNull(system.lastAudioFocusRequest) { "the player never asked for the sound" }
        rule.runOnUiThread { request.listener.onAudioFocusChange(change) }
        rule.waitForIdle()
    }

    private fun anotherAppTakesTheSoundForAMoment() = systemSays(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)

    private fun theSoundComesBack() = systemSays(AudioManager.AUDIOFOCUS_GAIN)

    private fun headphonesAreRemoved() {
        rule.activity.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        shadowOf(rule.activity.mainLooper).idle()
        rule.waitForIdle()
    }

    private fun assertPaused(message: String) {
        assertFalse(message, ShadowTrackPlayer.playing)
        rule.onNode(desc(Desc.PLAY)).assertExists()
    }

    @Test
    fun playing_claimsTheSoundAsAMovie_andPausingGivesItBack() {
        player.show(video())

        val request = checkNotNull(claimed)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN, request.focusGain)
        assertEquals(AudioAttributes.USAGE_MEDIA, request.audioAttributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_MOVIE, request.audioAttributes.contentType)
        assertNull("the sound was given back while the video plays", givenBack)

        player.tap(Desc.PAUSE)

        assertSame(request, givenBack)
    }

    @Test
    fun closingTheVideo_givesTheSoundBack() {
        player.show(video())

        player.tap(Desc.CLOSE)

        assertNotNull(givenBack)
    }

    @Test
    fun aShortInterruption_pausesTheVideo_andItContinuesAfterwards() {
        player.show(video())

        anotherAppTakesTheSoundForAMoment()
        assertPaused("the video played over the other app")

        theSoundComesBack()
        assertTrue("the video did not continue", ShadowTrackPlayer.playing)
        rule.onNode(desc(Desc.PAUSE)).assertExists()
    }

    @Test
    fun pausingByHandDuringAnInterruption_keepsTheVideoPausedAfterIt() {
        player.show(video())
        anotherAppTakesTheSoundForAMoment()

        player.tap(Desc.PLAY)
        assertTrue("play did nothing during the interruption", ShadowTrackPlayer.playing)
        player.tap(Desc.PAUSE)
        theSoundComesBack()

        assertPaused("the video started again after the user paused it")
    }

    @Test
    fun leavingTheAppDuringAnInterruption_keepsTheVideoPausedAfterIt() {
        player.show(video())
        anotherAppTakesTheSoundForAMoment()

        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        theSoundComesBack()

        assertFalse("the video played in the background", ShadowTrackPlayer.playing)
    }

    @Test
    fun losingTheSoundForGood_pausesTheVideo_andItStaysPaused() {
        player.show(video())

        systemSays(AudioManager.AUDIOFOCUS_LOSS)
        assertPaused("the video played over the other app")

        theSoundComesBack()
        assertPaused("the video started by itself")
    }

    @Test
    fun aNotificationSound_doesNotStopTheVideo() {
        player.show(video())

        systemSays(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        theSoundComesBack()

        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun removingTheHeadphones_pausesTheVideo_andPlayStartsItAgain() {
        player.show(video())

        headphonesAreRemoved()
        assertPaused("the sound moved to the speaker")

        player.tap(Desc.PLAY)
        assertTrue(ShadowTrackPlayer.playing)
        headphonesAreRemoved()
        assertPaused("the second removal was missed")
    }

    @Test
    @Config(sdk = [29])
    fun beforeAndroid13_removingTheHeadphonesPausesTheVideoToo() {
        player.show(video())

        headphonesAreRemoved()

        assertPaused("the sound moved to the speaker")
    }

    @Test
    fun removingTheHeadphonesDuringAnInterruption_keepsTheVideoPausedAfterIt() {
        player.show(video())
        anotherAppTakesTheSoundForAMoment()

        headphonesAreRemoved()
        theSoundComesBack()

        assertPaused("the video came back on the speaker")
    }

    @Test
    fun whileACallHoldsTheSound_playIsRefused_andAMessageSaysWhy() {
        player.show(video())
        player.tap(Desc.PAUSE)
        system.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)

        player.tap(Desc.PLAY)

        assertPaused("the video played over the call")
        assertEquals(REFUSED, ShadowToast.getTextOfLatestToast())

        system.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        player.tap(Desc.PLAY)
        assertTrue("the video stayed refused after the call", ShadowTrackPlayer.playing)
    }

    @Test
    fun aSilentVideo_leavesTheSoundAndTheHeadphonesAlone() {
        player.show(video(silent = true))

        assertNull("a video without sound stopped the music", claimed)
        headphonesAreRemoved()

        assertTrue(ShadowTrackPlayer.playing)
    }

    @Test
    fun aMergedGroup_claimsTheSoundOnceForAllItsFiles() {
        val (first, second) = showGroup(video("part1.mp4"), video("part2.mp4"))
        val request = checkNotNull(system.lastAudioFocusRequest)

        player.playToTheEnd()
        player.awaitPlaying(second)

        assertSame("${first.name} to ${second.name} asked again", request, system.lastAudioFocusRequest)
        assertNull("the sound was given back between two files", givenBack)
    }

    @Test
    fun aMergedGroupThatStartsSilent_claimsTheSoundWhenTheFirstSoundFilePlays() {
        val (_, second) = showGroup(video("part1.mp4", silent = true), video("part2.mp4"))
        assertNull(claimed)

        player.playToTheEnd()
        player.awaitPlaying(second)

        assertNotNull("the second file played over another app", claimed)
    }

    @Test
    fun aMergedGroupThatReachesSoundDuringACall_stopsAtThatFile() {
        showGroup(video("part1.mp4", silent = true), video("part2.mp4"))
        system.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)

        player.playToTheEnd()
        player.await { player.shownName == "part2.mp4" }

        assertPaused("the second file played over the call")
        assertEquals(REFUSED, ShadowToast.getTextOfLatestToast())
    }

    private fun showGroup(vararg parts: File): List<File> {
        runBlocking { fixture.merge(*parts) }
        player.show(parts.first())
        player.await { player.lengthMs == parts.size * ShadowTrackPlayer.DURATION_MS }
        return parts.toList()
    }
}
