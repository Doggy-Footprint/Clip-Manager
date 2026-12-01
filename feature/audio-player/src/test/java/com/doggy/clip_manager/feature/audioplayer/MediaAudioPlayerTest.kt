package com.doggy.clip_manager.feature.audioplayer

import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.IOException
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaAudioPlayerTest {
    private val tone = "/sdcard/test/audio/tone.mp3"
    private val unreadable = "/sdcard/test/audio/unreadable.mp3"

    @Before
    fun registerMedia() {
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(tone), ShadowMediaPlayer.MediaInfo(3_000, 0))
        ShadowMediaPlayer.addException(DataSource.toDataSource(unreadable), IOException("unreadable"))
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun load_preparesThenPausesWithTheFileDuration() {
        val player = MediaAudioPlayer()

        player.load(tone)
        assertEquals(PlaybackState.Preparing, player.state)
        advance(0)

        assertEquals(PlaybackState.Paused(3_000), player.state)
    }

    @Test
    fun toggle_playsThenPauses() {
        val player = MediaAudioPlayer()
        player.load(tone)
        advance(0)

        player.toggle()
        assertEquals(PlaybackState.Playing(3_000), player.state)
        player.toggle()

        assertEquals(PlaybackState.Paused(3_000), player.state)
    }

    @Test
    fun reachingTheEnd_completesAndToggleRestartsFromTheStart() {
        val player = MediaAudioPlayer()
        player.load(tone)
        advance(0)
        player.toggle()

        advance(3_000)
        assertEquals(PlaybackState.Completed(3_000), player.state)
        assertEquals(3_000L, player.positionMs)
        player.toggle()

        assertEquals(PlaybackState.Playing(3_000), player.state)
        assertEquals(0L, player.positionMs)
    }

    @Test
    fun seekAfterTheEnd_pausesAtTheTarget() {
        val player = MediaAudioPlayer()
        player.load(tone)
        advance(0)
        player.toggle()
        advance(3_000)

        player.seekTo(1_000)
        advance(0)

        assertEquals(PlaybackState.Paused(3_000), player.state)
        assertEquals(1_000L, player.positionMs)
    }

    @Test
    fun unreadableFile_isAnError() {
        val player = MediaAudioPlayer()

        player.load(unreadable)

        assertEquals(PlaybackState.Error, player.state)
    }
}
