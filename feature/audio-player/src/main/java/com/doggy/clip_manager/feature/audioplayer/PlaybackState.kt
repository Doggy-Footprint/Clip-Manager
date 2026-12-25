package com.doggy.clip_manager.feature.audioplayer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util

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

internal val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@OptIn(UnstableApi::class)
internal fun Player.playback(): PlaybackState {
    val durationMs = duration
    return when {
        playerError != null -> PlaybackState.Error
        playbackState == Player.STATE_ENDED -> PlaybackState.Completed(durationMs.coerceAtLeast(0))
        durationMs == C.TIME_UNSET -> if (playbackState == Player.STATE_IDLE) PlaybackState.Idle else PlaybackState.Preparing
        Util.shouldShowPlayButton(this) -> PlaybackState.Paused(durationMs)
        else -> PlaybackState.Playing(durationMs)
    }
}
