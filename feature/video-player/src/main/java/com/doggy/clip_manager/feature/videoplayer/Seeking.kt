package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.doggy.clip_manager.feature.videoplayer.engine.ScrubThrottle
import com.doggy.clip_manager.feature.videoplayer.engine.SeekHistory
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode

internal class Seeking(private val playback: TimelinePlayer) {
    private var history = SeekHistory()
    private var gestures = SeekGestureRecorder(history)
    private val throttle = ScrubThrottle()
    private var playsAfterDrag = false

    var isDragging: Boolean by mutableStateOf(false)
        private set
    var canBack: Boolean by mutableStateOf(false)
        private set
    var canForward: Boolean by mutableStateOf(false)
        private set

    fun reset() {
        isDragging = false
        forget()
    }

    fun forget() {
        history = SeekHistory()
        gestures = SeekGestureRecorder(history)
        showHistory()
    }

    fun resumedFrom(startMs: Long) {
        history.record(startMs)
        showHistory()
    }

    fun drag(positionMs: Long) {
        if (!isDragging) {
            isDragging = true
            gestures.onGestureStart(playback.currentMs())
            playsAfterDrag = playback.isPlaying
            playback.pause()
            throttle.onDragStart()
        }
        gestures.onChange()
        throttle.onDrag(positionMs)?.let { playback.seekTo(it, SeekMode.SCRUB) }
        playback.previewPosition(positionMs)
    }

    fun drop(positionMs: Long) {
        playback.seekTo(positionMs, SeekMode.EXACT)
        throttle.onDragEnd()
        isDragging = false
        gestures.onFinished()
        showHistory()
        if (playsAfterDrag) playback.play()
    }

    fun to(positionMs: Long) = playback.seekTo(skipTargetMs(positionMs, 0L, playback.timeline.durationMs), SeekMode.EXACT)

    fun skip(deltaMs: Long) = to(playback.currentMs() + deltaMs)

    fun back() {
        history.back(playback.currentMs())?.let { playback.seekTo(it, SeekMode.EXACT) }
        showHistory()
    }

    fun forward() {
        history.forward(playback.currentMs())?.let { playback.seekTo(it, SeekMode.EXACT) }
        showHistory()
    }

    private fun showHistory() {
        canBack = history.canBack
        canForward = history.canForward
    }
}
