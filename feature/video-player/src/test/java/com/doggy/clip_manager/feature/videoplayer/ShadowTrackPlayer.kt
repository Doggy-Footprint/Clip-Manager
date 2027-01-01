package com.doggy.clip_manager.feature.videoplayer

import android.view.Surface
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicLong

@Implements(className = "com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer")
class ShadowTrackPlayer {
    @Implementation
    fun nativeOpen(path: String): Long {
        val name = File(path).name
        slowOpening?.await()
        if (name in unreadable) {
            calls += "cannot open $name"
            return 0L
        }
        val handle = handles.incrementAndGet()
        names[handle] = name
        opened += handle
        calls += "open $name"
        return handle
    }

    @Implementation
    fun nativeLengthMs(path: String): Long {
        val name = File(path).name
        slowOpening?.await()
        return if (name in unreadable) NOT_A_VIDEO else durationsMs[name] ?: durationMs
    }

    @Implementation
    fun nativeInheritDecoderChoice(handle: Long, previous: Long) {
        check(handle in opened && previous in opened) { "a released player was used" }
        names[handle]?.let { decodesLike[it] = names.getValue(previous) }
    }

    @Implementation
    fun nativeSetSurface(handle: Long, surface: Surface?) {
        if (surface != null) onScreen += handle else onScreen -= handle
        mostOnScreen = maxOf(mostOnScreen, onScreen.size)
        calls += if (surface != null) "draw ${names[handle]}" else "stop drawing ${names[handle]}"
    }

    @Implementation
    fun nativeIsSeeking(handle: Long): Boolean = pictureIsLate

    @Implementation
    fun nativeSetSpeed(handle: Long, speed: Float) {
        speeds[handle] = speed
    }

    @Implementation
    fun nativeViewRotation(handle: Long): Int = turnedBy[names[handle]] ?: 0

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
        calls += "play ${names[handle]}"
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
    fun nativeVideoWidth(handle: Long): Int = sizes[names[handle]]?.first ?: videoWidth

    @Implementation
    fun nativeVideoHeight(handle: Long): Int = sizes[names[handle]]?.second ?: videoHeight

    @Implementation
    fun nativeTrackIds(handle: Long): IntArray = intArrayOf(1, 0, 1, 0, 0, 2, 0, 1, 0, 0, 3, 1, 1, 1, 0)

    @Implementation
    fun nativeTrackLabels(handle: Long): Array<String> = arrayOf("eng", "", "kor", "", "", "")

    @Implementation
    fun nativeAudioTrack(handle: Long): Int = if (names[handle] in silent) NO_AUDIO_TRACK else audioTrack

    @Implementation
    fun nativeSelectAudioTrack(handle: Long, streamIndex: Int): Boolean {
        selectedAudio += streamIndex
        audioTrack = streamIndex
        return true
    }

    @Implementation
    fun nativeRelease(handle: Long) {
        released = true
        opened -= handle
        onScreen -= handle
        calls += "release ${names[handle]}"
        if (handle == active) playing = false
    }

    @Implementation
    fun nativeSubtitleText(handle: Long, streamIndex: Int, positionMs: Long): String? =
        "내장 자막 $streamIndex".takeIf { positionMs == POSITION_MS }

    companion object {
        const val POSITION_MS = 1_000L
        const val DURATION_MS = 7_000L
        private const val NO_PLAYER = 0L
        private const val NOT_A_VIDEO = -1L
        private const val NO_AUDIO_TRACK = -1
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
        val speedOfPlayingFile: Float? get() = speeds[active]
        private val speeds = ConcurrentHashMap<Long, Float>()
        private val opened = CopyOnWriteArrayList<Long>()
        private val onScreen = ConcurrentHashMap.newKeySet<Long>()
        val openFiles: List<String> get() = opened.mapNotNull(names::get)
        var mostOnScreen = 0
        val decodesLike = ConcurrentHashMap<String, String>()
        val calls = CopyOnWriteArrayList<String>()
        var pictureIsLate = false

        @Volatile
        var slowOpening: CountDownLatch? = null
        val sizes = ConcurrentHashMap<String, Pair<Int, Int>>()
        val turnedBy = ConcurrentHashMap<String, Int>()
        val durationsMs = ConcurrentHashMap<String, Long>()
        val unreadable = mutableSetOf<String>()
        val silent = mutableSetOf<String>()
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
            speeds.clear()
            opened.clear()
            onScreen.clear()
            mostOnScreen = 0
            decodesLike.clear()
            calls.clear()
            pictureIsLate = false
            slowOpening = null
            sizes.clear()
            turnedBy.clear()
            names.clear()
            positions.clear()
            durationsMs.clear()
            unreadable.clear()
            silent.clear()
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
