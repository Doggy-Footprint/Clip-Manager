package com.doggy.clip_manager.feature.audioplayer

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer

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

internal data class PlayerSnapshot(
    val playback: PlaybackState,
    val canPrevious: Boolean,
    val canNext: Boolean,
    val repeat: RepeatMode,
    val shuffle: Boolean,
    val speed: Float,
    val metadata: MediaMetadata,
)

private fun Player.snapshot() = PlayerSnapshot(
    playback = playback(),
    canPrevious = hasPreviousMediaItem(),
    canNext = hasNextMediaItem(),
    repeat = RepeatMode.of(repeatMode),
    shuffle = shuffleModeEnabled,
    speed = playbackParameters.speed,
    metadata = mediaMetadata,
)

@Composable
internal fun rememberSnapshot(player: Player): PlayerSnapshot {
    var snapshot by remember(player) { mutableStateOf(player.snapshot()) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                snapshot = player.snapshot()
            }
        }
        player.addListener(listener)
        snapshot = player.snapshot()
        onDispose { player.removeListener(listener) }
    }
    return snapshot
}

@Composable
internal fun rememberAudioPlayer(extract: Extract): ExoPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember { queuePlayer(context, extract) }
    DisposableEffect(player) {
        NowPlaying.start(context, player)
        onDispose { NowPlaying.end(player) }
    }
    return player
}
