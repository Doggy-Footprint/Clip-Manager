package com.doggy.clip_manager.ui

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(className = "com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer")
class ShadowNativePlayer {
    @Implementation
    fun nativeOpen(path: String): Long {
        openedPaths += path
        return 1L
    }

    @Implementation
    fun nativeDurationMs(handle: Long): Long = 10_000L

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

    companion object {
        var playing = false
        val openedPaths = mutableListOf<String>()

        @JvmStatic
        @Implementation
        fun __staticInitializer__() = Unit
    }
}
