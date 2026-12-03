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
    private var completions = 0

    @Before
    fun registerMedia() {
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(tone), ShadowMediaPlayer.MediaInfo(3_000, 0))
        ShadowMediaPlayer.addException(DataSource.toDataSource(unreadable), IOException("unreadable"))
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun playingTone(): MediaAudioPlayer = MediaAudioPlayer().apply {
        load(tone) { completions++ }
        advance(0)
    }

    @Test
    fun load_preparesThenPlaysWithTheFileDuration() {
        val player = MediaAudioPlayer()

        player.load(tone) {}
        assertEquals(PlaybackState.Preparing, player.state)
        advance(0)

        assertEquals(PlaybackState.Playing(3_000), player.state)
    }

    @Test
    fun toggle_pausesThenResumes() {
        val player = playingTone()

        player.toggle()
        assertEquals(PlaybackState.Paused(3_000), player.state)
        player.toggle()

        assertEquals(PlaybackState.Playing(3_000), player.state)
    }

    @Test
    fun reachingTheEnd_completesOnceAndToggleRestartsFromTheStart() {
        val player = playingTone()

        advance(3_000)
        assertEquals(PlaybackState.Completed(3_000), player.state)
        assertEquals(3_000L, player.positionMs)
        assertEquals(1, completions)
        player.toggle()

        assertEquals(PlaybackState.Playing(3_000), player.state)
        assertEquals(0L, player.positionMs)
    }

    @Test
    fun seekAfterTheEnd_pausesAtTheTarget() {
        val player = playingTone()
        advance(3_000)

        player.seekTo(1_000)
        advance(0)

        assertEquals(PlaybackState.Paused(3_000), player.state)
        assertEquals(1_000L, player.positionMs)
    }

    @Test
    fun unreadableFile_isAnError() {
        val player = MediaAudioPlayer()

        player.load(unreadable) { completions++ }

        assertEquals(PlaybackState.Error, player.state)
        assertEquals(0, completions)
    }

    @Test
    fun speed_chosenWhilePaused_staysPausedAndCarriesToTheNextFile() {
        val player = playingTone()
        player.toggle()

        player.setSpeed(1.5f)
        assertEquals(PlaybackState.Paused(3_000), player.state)
        player.load(tone) {}
        advance(0)

        assertEquals(PlaybackState.Playing(3_000), player.state)
        assertEquals(1.5f, player.speed)
    }
}
