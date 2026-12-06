package com.doggy.clip_manager.core.testing.compose

import android.os.Looper
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.Shadows

fun ComposeTestRule.waitRunningMain(timeoutMillis: Long, condition: () -> Boolean) =
    waitUntil(timeoutMillis) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        condition()
    }
