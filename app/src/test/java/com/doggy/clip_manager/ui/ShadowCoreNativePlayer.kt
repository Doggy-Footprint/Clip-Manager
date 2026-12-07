package com.doggy.clip_manager.ui

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(className = "com.doggy.clip_manager.core.player.NativePlayer")
class ShadowCoreNativePlayer {
    private val player = ShadowNativePlayer()

    @Implementation
    fun nativeOpen(path: String): Long = player.nativeOpen(path)

    @Implementation
    fun nativeDurationMs(handle: Long): Long = player.nativeDurationMs(handle)

    @Implementation
    fun nativePlay(handle: Long) = player.nativePlay(handle)

    @Implementation
    fun nativePause(handle: Long) = player.nativePause(handle)

    @Implementation
    fun nativeIsPlaying(handle: Long): Boolean = player.nativeIsPlaying(handle)

    companion object {
        @JvmStatic
        @Implementation
        fun __staticInitializer__() = Unit
    }
}
