package com.doggy.clip_manager.feature.audioplayer

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.view.View
import androidx.media3.session.MediaSession
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import dagger.hilt.internal.GeneratedComponent
import dagger.hilt.internal.GeneratedComponentManager
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class PlaybackApp : Application(), GeneratedComponentManager<Any> {
    internal lateinit var playback: AudioPlayback
    internal lateinit var floatingPlayer: FloatingPlayer

    override fun generatedComponent(): Any = object : PlaybackServiceEntryPoint, GeneratedComponent {
        override fun playback() = playback

        override fun floatingPlayer() = floatingPlayer
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = PlaybackApp::class)
class AudioPlaybackServiceTest {
    private val tone = audio("tone.mp3")
    private val bed = AudioTestBed()
    private val player = FakePlayer()
    private val playback = bed.playback(player)
    private val controller = Robolectric.buildService(AudioPlaybackService::class.java)
    private val caller = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
        appContext.packageName, Process.myPid(), Process.myUid(), 0, 0, true, Bundle.EMPTY, true,
    )
    private var destroyed = false

    init {
        (appContext as PlaybackApp).let {
            it.playback = playback
            it.floatingPlayer = FloatingPlayer(playback, bed.floating, TestAppSettingsRepository())
        }
    }

    @After
    fun end() {
        if (!destroyed) controller.destroy()
        playback.close()
    }

    private fun started(request: OpenRequest.File = tone): AudioPlaybackService {
        playback.show(listOf(request), request)
        return controller.create().startCommand(0, 1).get()
    }

    @Test
    fun start_hostsThePlayerInAMediaSession() {
        val service = started()

        assertSame(player, service.onGetSession(caller)?.player)
        assertFalse(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun closingPlayback_stopsTheService() {
        val service = started()

        playback.close()

        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun minimizing_keepsTheServiceAndPlaybackGoing() {
        val service = started()

        playback.minimize()

        assertFalse(shadowOf(service).isStoppedBySelf)
        assertTrue(player.isPlaying)
    }

    @Test
    fun swipingTheAppAwayWhilePlaying_keepsPlaying() {
        val service = started()

        service.onTaskRemoved(Intent())

        assertTrue(player.isPlaying)
        assertFalse(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun swipingTheAppAwayWhilePaused_closesPlayback() {
        val service = started()
        player.pause()

        service.onTaskRemoved(Intent())

        assertNull(playback.state.value)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun destroy_releasesTheSession() {
        val service = started()

        controller.destroy()
        destroyed = true

        assertNull(service.onGetSession(caller))
    }

    @Test
    fun startedWithNothingToPlay_stopsItself() {
        val service = controller.create().startCommand(0, 1).get()

        assertTrue(shadowOf(service).isStoppedBySelf)
        assertNull(service.onGetSession(caller))
    }

    @Test
    fun stoppingTheService_takesTheFloatingPlayerAway() = runTest {
        allowOverlay(true)
        bed.floating.turn(on = true)
        started()
        shadowOf(appContext.mainLooper).idle()
        assertEquals(1, floatingWindows().size)

        controller.destroy()
        destroyed = true
        shadowOf(appContext.mainLooper).idle()

        assertEquals(emptyList<View>(), floatingWindows())
    }
}
