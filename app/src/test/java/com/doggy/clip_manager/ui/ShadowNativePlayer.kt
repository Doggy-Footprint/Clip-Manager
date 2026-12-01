package com.doggy.clip_manager.ui

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(className = "com.doggy.clip_manager.core.player.NativePlayer")
class ShadowNativePlayer {
    @Implementation
    fun nativeOpen(path: String): Long = 1L

    @Implementation
    fun nativeDurationMs(handle: Long): Long = 10_000L

    companion object {
        @JvmStatic
        @Implementation
        fun __staticInitializer__() = Unit
    }
}
