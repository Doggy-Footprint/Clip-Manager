package com.doggy.clip_manager.core.testing.util

import android.os.Looper
import org.robolectric.Shadows

private const val POLL_MILLIS = 5L

fun awaitRunningMain(timeoutMillis: Long, condition: () -> Boolean) {
    val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
    val deadline = System.nanoTime() + timeoutMillis * 1_000_000
    while (true) {
        mainLooper.idle()
        if (condition()) return
        check(System.nanoTime() < deadline) { "condition not met within ${timeoutMillis}ms of running the main looper" }
        Thread.sleep(POLL_MILLIS)
    }
}
