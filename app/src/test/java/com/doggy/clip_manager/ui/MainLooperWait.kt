package com.doggy.clip_manager.ui

import android.os.Looper
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.Shadows

internal fun ComposeTestRule.waitRunningMain(timeoutMs: Long, condition: () -> Boolean) {
    waitUntil(timeoutMs) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        condition()
    }
}
