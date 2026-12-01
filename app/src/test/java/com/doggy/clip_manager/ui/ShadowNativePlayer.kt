package com.doggy.clip_manager.ui

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * The FFmpeg player library is built for Android ABIs only, so the JVM cannot load it. This shadow
 * skips the library load and reports every file as an opened ten-second clip; the remaining native
 * calls return Robolectric's defaults.
 */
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
