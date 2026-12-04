package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.model.SeekMode
import com.doggy.clip_manager.core.player.NativePlayer

internal enum class RepeatMode { OFF, ONE, ALL }

internal enum class EndAction { STOP, REPLAY, NEXT, FIRST }

internal fun endAction(mode: RepeatMode, hasNext: Boolean): EndAction = when (mode) {
    RepeatMode.OFF -> if (hasNext) EndAction.NEXT else EndAction.STOP
    RepeatMode.ONE -> EndAction.REPLAY
    RepeatMode.ALL -> if (hasNext) EndAction.NEXT else EndAction.FIRST
}

internal fun NativePlayer.finish(mode: RepeatMode, queue: PlayQueue?) {
    when (endAction(mode, queue?.has(1) == true)) {
        EndAction.STOP -> pause()
        EndAction.REPLAY -> seekTo(0, SeekMode.EXACT)
        EndAction.NEXT -> queue?.move(1)
        EndAction.FIRST -> if (queue?.moveToFirst() != true) seekTo(0, SeekMode.EXACT)
    }
}
