package com.doggy.clip_manager.feature.videoplayer

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(className = "com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer")
class ShadowTrackPlayer {
    @Implementation
    fun nativeOpen(path: String): Long = 1L

    @Implementation
    fun nativeDurationMs(handle: Long): Long = durationMs

    @Implementation
    fun nativePositionMs(handle: Long): Long {
        positionReads++
        return positionMs
    }

    @Implementation
    fun nativePlay(handle: Long) {
        playing = true
    }

    @Implementation
    fun nativePause(handle: Long) {
        playing = false
    }

    @Implementation
    fun nativeIsPlaying(handle: Long): Boolean = playing

    @Implementation
    fun nativeIsEnded(handle: Long): Boolean = ended

    @Implementation
    fun nativeSeekTo(handle: Long, positionMs: Long, mode: Int) {
        seeks += positionMs to mode
        Companion.positionMs = positionMs
        ended = false
    }

    @Implementation
    fun nativeVideoWidth(handle: Long): Int = videoWidth

    @Implementation
    fun nativeVideoHeight(handle: Long): Int = videoHeight

    @Implementation
    fun nativeTrackIds(handle: Long): IntArray = intArrayOf(1, 0, 1, 0, 0, 2, 0, 1, 0, 0, 3, 1, 1, 1, 0)

    @Implementation
    fun nativeTrackLabels(handle: Long): Array<String> = arrayOf("eng", "", "kor", "", "", "")

    @Implementation
    fun nativeAudioTrack(handle: Long): Int = audioTrack

    @Implementation
    fun nativeSelectAudioTrack(handle: Long, streamIndex: Int): Boolean {
        selectedAudio += streamIndex
        audioTrack = streamIndex
        return true
    }

    @Implementation
    fun nativeRelease(handle: Long) {
        released = true
        playing = false
    }

    @Implementation
    fun nativeSubtitleText(handle: Long, streamIndex: Int, positionMs: Long): String? =
        "내장 자막 $streamIndex".takeIf { positionMs == POSITION_MS }

    companion object {
        const val POSITION_MS = 1_000L
        const val DURATION_MS = 7_000L
        var playing = false
        var ended = false
        var released = false
        var positionReads = 0
        var durationMs = DURATION_MS
        var positionMs = POSITION_MS
        var videoWidth = 0
        var videoHeight = 0
        var audioTrack = 1
        val selectedAudio = mutableListOf<Int>()
        val seeks = mutableListOf<Pair<Long, Int>>()

        fun reset() {
            playing = false
            ended = false
            released = false
            positionReads = 0
            durationMs = DURATION_MS
            positionMs = POSITION_MS
            videoWidth = 0
            videoHeight = 0
            audioTrack = 1
            selectedAudio.clear()
            seeks.clear()
        }

        @JvmStatic
        @Implementation
        fun __staticInitializer__() = Unit
    }
}
