package com.doggy.clip_manager.feature.mainlayer

import com.doggy.clip_manager.core.player.SeekHistory
import com.doggy.clip_manager.core.player.isTapSeek

/** Records the pre-seek position into [history] only when a slider gesture turns out to be a tap. */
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
