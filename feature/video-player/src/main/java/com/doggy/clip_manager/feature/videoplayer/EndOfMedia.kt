package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.model.SeekMode
import com.doggy.clip_manager.core.player.NativePlayer

private const val END_TOLERANCE_MS = 1_000L

internal enum class RepeatMode { OFF, ONE, ALL }

internal enum class EndAction { STOP, REPLAY, NEXT, FIRST }

internal fun endAction(mode: RepeatMode, hasNext: Boolean): EndAction = when (mode) {
    RepeatMode.OFF -> if (hasNext) EndAction.NEXT else EndAction.STOP
    RepeatMode.ONE -> EndAction.REPLAY
    RepeatMode.ALL -> if (hasNext) EndAction.NEXT else EndAction.FIRST
}

internal fun isAtEnd(positionMs: Long, durationMs: Long, isSeeking: Boolean): Boolean =
    !isSeeking && durationMs > 0 && positionMs >= durationMs - END_TOLERANCE_MS

internal fun reachedEnd(previousPositionMs: Long, positionMs: Long, durationMs: Long, isPlaying: Boolean, isSeeking: Boolean): Boolean =
    isPlaying && positionMs == previousPositionMs && isAtEnd(positionMs, durationMs, isSeeking)

internal fun NativePlayer.finish(mode: RepeatMode, queue: PlayQueue?) {
    when (endAction(mode, queue?.has(1) == true)) {
        EndAction.STOP -> pause()
        EndAction.REPLAY -> seekTo(0, SeekMode.KEYFRAME)
        EndAction.NEXT -> queue?.move(1)
        EndAction.FIRST -> if (queue?.moveToFirst() != true) seekTo(0, SeekMode.KEYFRAME)
    }
}
