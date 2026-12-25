package com.doggy.clip_manager.feature.videoplayer

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Implements(className = "com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer")
class ShadowTrackPlayer {
    @Implementation
    fun nativeOpen(path: String): Long {
        val name = File(path).name
        if (name in unreadable) return 0L
        val handle = handles.incrementAndGet()
        names[handle] = name
        return handle
    }

    @Implementation
    fun nativeDurationMs(handle: Long): Long = durationsMs[names[handle]] ?: durationMs

    @Implementation
    fun nativePositionMs(handle: Long): Long {
        positionReads++
        return positions[handle] ?: startMs
    }

    @Implementation
    fun nativePlay(handle: Long) {
        use(handle)
        playing = true
    }

    @Implementation
    fun nativePause(handle: Long) {
        if (handle == active) playing = false
    }

    @Implementation
    fun nativeIsPlaying(handle: Long): Boolean = playing && handle == active

    @Implementation
    fun nativeIsEnded(handle: Long): Boolean = ended && handle == active

    @Implementation
    fun nativeSeekTo(handle: Long, positionMs: Long, mode: Int) {
        use(handle)
        seeks += positionMs to mode
        positions[handle] = positionMs
        ended = false
    }

    private fun use(handle: Long) {
        if (handle != active) ended = false
        active = handle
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
        if (handle == active) playing = false
    }

    @Implementation
    fun nativeSubtitleText(handle: Long, streamIndex: Int, positionMs: Long): String? =
        "내장 자막 $streamIndex".takeIf { positionMs == POSITION_MS }

    companion object {
        const val POSITION_MS = 1_000L
        const val DURATION_MS = 7_000L
        private const val NO_PLAYER = 0L
        private val handles = AtomicLong()
        private val names = ConcurrentHashMap<Long, String>()
        private val positions = ConcurrentHashMap<Long, Long>()
        private var active = NO_PLAYER
        private var startMs = POSITION_MS
        var playing = false
        var ended = false
        var released = false
        var positionReads = 0
        var durationMs = DURATION_MS
        var positionMs: Long
            get() = positions[active] ?: startMs
            set(value) {
                if (active == NO_PLAYER) startMs = value else positions[active] = value
            }
        val playingFile: String? get() = names[active]
        val durationsMs = ConcurrentHashMap<String, Long>()
        val unreadable = mutableSetOf<String>()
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
            active = NO_PLAYER
            startMs = POSITION_MS
            names.clear()
            positions.clear()
            durationsMs.clear()
            unreadable.clear()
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
