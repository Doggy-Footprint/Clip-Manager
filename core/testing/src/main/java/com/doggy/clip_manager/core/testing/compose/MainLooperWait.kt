package com.doggy.clip_manager.core.testing.compose

import android.os.Looper
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.Shadows

private const val ROUND_MILLIS = 10L
private const val NO_DEADLINE = Long.MAX_VALUE / 1_000_000

fun ComposeTestRule.waitRunningMain(timeoutMillis: Long, condition: () -> Boolean) {
    var roundsLeft = timeoutMillis / ROUND_MILLIS
    waitUntil(NO_DEADLINE) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        condition().also { met ->
            if (!met && roundsLeft-- <= 0) throw ComposeTimeoutException("condition not met in ${timeoutMillis / ROUND_MILLIS} rounds of running the main looper")
        }
    }
}
