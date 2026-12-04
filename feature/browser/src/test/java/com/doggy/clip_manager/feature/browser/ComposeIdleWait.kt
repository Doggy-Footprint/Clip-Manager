package com.doggy.clip_manager.feature.browser

import androidx.compose.ui.test.junit4.ComposeTestRule

internal fun ComposeTestRule.idleUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) =
    waitUntil(timeoutMillis) {
        waitForIdle()
        condition()
    }
