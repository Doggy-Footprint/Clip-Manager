package com.doggy.clip_manager.feature.videoplayer.engine

import android.view.Surface

class NativePlayer {
    private var handle: Long = 0

    fun open(path: String): Boolean {
        release()
        handle = nativeOpen(path)
        return handle != 0L
    }

    fun lengthMs(path: String): Long? = nativeLengthMs(path).takeIf { it >= 0 }

    fun inheritDecoderChoice(previous: NativePlayer) {
        if (handle != 0L && previous.handle != 0L) nativeInheritDecoderChoice(handle, previous.handle)
    }

    fun setSurface(surface: Surface?) {
        if (handle != 0L) nativeSetSurface(handle, surface)
    }

    fun play() {
        if (handle != 0L) nativePlay(handle)
    }

    fun pause() {
        if (handle != 0L) nativePause(handle)
    }

    fun isPlaying(): Boolean = if (handle != 0L) nativeIsPlaying(handle) else false

    fun isSeeking(): Boolean = if (handle != 0L) nativeIsSeeking(handle) else false

    fun isEnded(): Boolean = if (handle != 0L) nativeIsEnded(handle) else false

    fun seekTo(positionMs: Long, mode: SeekMode) {
        if (handle != 0L) nativeSeekTo(handle, positionMs, mode.nativeValue)
    }

    fun setSpeed(speed: Float) {
        if (handle != 0L) nativeSetSpeed(handle, speed)
    }

    fun positionMs(): Long = if (handle != 0L) nativePositionMs(handle) else 0L

    fun durationMs(): Long = if (handle != 0L) nativeDurationMs(handle) else 0L

    fun videoWidth(): Int = if (handle != 0L) nativeVideoWidth(handle) else 0

    fun videoHeight(): Int = if (handle != 0L) nativeVideoHeight(handle) else 0

    fun viewRotationDegrees(): Int = if (handle != 0L) nativeViewRotation(handle) else 0

    fun tracks(): List<MediaTrack> =
        if (handle != 0L) mediaTracks(nativeTrackIds(handle), nativeTrackLabels(handle)) else emptyList()

    fun audioTrack(): Int? = if (handle != 0L) nativeAudioTrack(handle).takeIf { it >= 0 } else null

    fun selectAudioTrack(streamIndex: Int): Boolean = handle != 0L && nativeSelectAudioTrack(handle, streamIndex)

    fun subtitleText(streamIndex: Int, positionMs: Long): String? =
        if (handle != 0L) nativeSubtitleText(handle, streamIndex, positionMs) else null

    fun release() {
        if (handle != 0L) {
            nativeRelease(handle)
            handle = 0
        }
    }

    private external fun nativeOpen(path: String): Long
    private external fun nativeLengthMs(path: String): Long
    private external fun nativeInheritDecoderChoice(handle: Long, previous: Long)
    private external fun nativeSetSurface(handle: Long, surface: Surface?)
    private external fun nativePlay(handle: Long)
    private external fun nativePause(handle: Long)
    private external fun nativeIsPlaying(handle: Long): Boolean
    private external fun nativeIsSeeking(handle: Long): Boolean
    private external fun nativeIsEnded(handle: Long): Boolean
    private external fun nativeSeekTo(handle: Long, positionMs: Long, mode: Int)
    private external fun nativeSetSpeed(handle: Long, speed: Float)
    private external fun nativePositionMs(handle: Long): Long
    private external fun nativeDurationMs(handle: Long): Long
    private external fun nativeVideoWidth(handle: Long): Int
    private external fun nativeVideoHeight(handle: Long): Int
    private external fun nativeViewRotation(handle: Long): Int
    private external fun nativeTrackIds(handle: Long): IntArray?
    private external fun nativeTrackLabels(handle: Long): Array<String>?
    private external fun nativeAudioTrack(handle: Long): Int
    private external fun nativeSelectAudioTrack(handle: Long, streamIndex: Int): Boolean
    private external fun nativeSubtitleText(handle: Long, streamIndex: Int, positionMs: Long): String?
    private external fun nativeRelease(handle: Long)

    companion object {
        init {
            System.loadLibrary("clipplayer")
        }
    }
}
