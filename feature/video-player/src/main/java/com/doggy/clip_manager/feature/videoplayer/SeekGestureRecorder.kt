package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.feature.videoplayer.engine.SeekHistory
import com.doggy.clip_manager.feature.videoplayer.engine.isTapSeek

internal class SeekGestureRecorder(private val history: SeekHistory) {
    private var positionBeforeMs = 0L
    private var changeCount = 0

    fun onGestureStart(positionBeforeMs: Long) {
        this.positionBeforeMs = positionBeforeMs
        changeCount = 0
    }

    fun onChange() {
        changeCount++
    }

    fun onFinished() {
        if (isTapSeek(changeCount)) history.record(positionBeforeMs)
    }
}
