package com.doggy.clip_manager.feature.audioplayer

import android.os.Bundle
import android.os.Process
import androidx.media3.session.MediaSession
import org.junit.After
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioPlaybackServiceTest {
    private val player = testPlayer()
    private val controller = Robolectric.buildService(AudioPlaybackService::class.java)
    private val caller = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
        appContext.packageName, Process.myPid(), Process.myUid(), 0, 0, true, Bundle.EMPTY, true,
    )

    private var destroyed = false

    @After
    fun end() {
        if (!destroyed) controller.destroy()
        NowPlaying.end(player)
    }

    private fun started(): AudioPlaybackService {
        NowPlaying.start(appContext, player)
        return controller.create().startCommand(0, 1).get()
    }

    @Test
    fun start_hostsTheViewersPlayerInAMediaSession() {
        val service = started()

        assertSame(player, service.onGetSession(caller)?.player)
        assertFalse(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun theViewerClearingItsPlaylist_stopsTheService() {
        val service = started()
        player.setMediaItem(audio("tone.mp3").mediaItem())

        player.clearMediaItems()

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
}
