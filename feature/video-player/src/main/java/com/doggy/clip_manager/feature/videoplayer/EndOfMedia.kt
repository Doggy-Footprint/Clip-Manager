package com.doggy.clip_manager.feature.videoplayer

internal enum class RepeatMode { OFF, ONE, ALL }

internal enum class EndAction { STOP, REPLAY, NEXT, FIRST }

internal fun endAction(mode: RepeatMode, hasNext: Boolean): EndAction = when (mode) {
    RepeatMode.OFF -> if (hasNext) EndAction.NEXT else EndAction.STOP
    RepeatMode.ONE -> EndAction.REPLAY
    RepeatMode.ALL -> if (hasNext) EndAction.NEXT else EndAction.FIRST
}
