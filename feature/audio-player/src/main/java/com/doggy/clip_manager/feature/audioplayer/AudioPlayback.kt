package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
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

internal data class ResumePoint(
    val mediaId: String,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val repeat: RepeatMode,
    val shuffle: Boolean,
)

private fun Player.resumePoint(): ResumePoint? = currentMediaItem?.let {
    ResumePoint(it.mediaId, currentPosition, playWhenReady, playbackParameters.speed, RepeatMode.of(repeatMode), shuffleModeEnabled)
}

private class Restored(val point: ResumePoint?)

@Composable
internal fun rememberSavedResumePoint(player: Player): ResumePoint? = rememberSaveable(
    saver = Saver<Restored, List<Any>>(
        save = { player.resumePoint()?.run { listOf(mediaId, positionMs, playing, speed, repeat.name, shuffle) } },
        restore = { Restored(ResumePoint(it[0] as String, it[1] as Long, it[2] as Boolean, it[3] as Float, RepeatMode.valueOf(it[4] as String), it[5] as Boolean)) },
    ),
) { Restored(null) }.point

@Composable
internal fun rememberAudioPlayer(extract: Extract): Player {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current
    val player = remember { NowPlaying.player ?: queuePlayer(context, extract) }
    DisposableEffect(player) {
        NowPlaying.start(context, player)
        onDispose { if (activity?.isChangingConfigurations != true) NowPlaying.end(player) }
    }
    return player
}
