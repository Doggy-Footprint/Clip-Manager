package com.doggy.clip_manager.feature.audioplayer

import android.media.MediaPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.io.IOException

internal sealed interface PlaybackState {
    data object Idle : PlaybackState

    data object Preparing : PlaybackState

    data object Error : PlaybackState

    sealed interface Loaded : PlaybackState {
        val durationMs: Long
    }

    data class Playing(override val durationMs: Long) : Loaded

    data class Paused(override val durationMs: Long) : Loaded

    data class Completed(override val durationMs: Long) : Loaded
}

internal interface AudioPlayer {
    val state: PlaybackState
    val positionMs: Long

    fun load(path: String, onCompleted: () -> Unit)

    fun toggle()

    fun restart()

    fun seekTo(positionMs: Long)
}

internal class MediaAudioPlayer : AudioPlayer {
    private val player = MediaPlayer()
    private var onCompleted: () -> Unit = {}

    override var state: PlaybackState by mutableStateOf(PlaybackState.Idle)
        private set

    override val positionMs: Long
        get() = when (val current = state) {
            is PlaybackState.Completed -> current.durationMs
            is PlaybackState.Loaded -> player.currentPosition.toLong()
            PlaybackState.Idle, PlaybackState.Preparing, PlaybackState.Error -> 0L
        }

    init {
        player.setOnPreparedListener { start(durationOf(it)) }
        player.setOnCompletionListener {
            state = PlaybackState.Completed(durationOf(it))
            onCompleted()
        }
        player.setOnErrorListener { _, _, _ ->
            state = PlaybackState.Error
            true
        }
    }

    override fun load(path: String, onCompleted: () -> Unit) {
        this.onCompleted = onCompleted
        player.reset()
        state = PlaybackState.Preparing
        try {
            player.setDataSource(path)
        } catch (e: IOException) {
            state = PlaybackState.Error
            return
        }
        player.prepareAsync()
    }

    override fun toggle() {
        when (val current = state) {
            is PlaybackState.Playing -> {
                player.pause()
                state = PlaybackState.Paused(current.durationMs)
            }
            is PlaybackState.Paused -> start(current.durationMs)
            is PlaybackState.Completed -> restart()
            PlaybackState.Idle, PlaybackState.Preparing, PlaybackState.Error -> Unit
        }
    }

    override fun restart() {
        val current = state as? PlaybackState.Loaded ?: return
        player.seekTo(0)
        start(current.durationMs)
    }

    override fun seekTo(positionMs: Long) {
        val current = state
        if (current !is PlaybackState.Loaded) return
        player.seekTo(positionMs.toInt())
        if (current is PlaybackState.Completed) state = PlaybackState.Paused(current.durationMs)
    }

    fun release() {
        player.release()
    }

    private fun start(durationMs: Long) {
        player.start()
        state = PlaybackState.Playing(durationMs)
    }

    private fun durationOf(player: MediaPlayer): Long = maxOf(player.duration, 0).toLong()
}

@Composable
internal fun rememberMediaAudioPlayer(): MediaAudioPlayer {
    val player = remember { MediaAudioPlayer() }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}
