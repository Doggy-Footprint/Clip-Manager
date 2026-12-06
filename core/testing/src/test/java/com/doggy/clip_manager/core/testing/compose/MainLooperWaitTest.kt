package com.doggy.clip_manager.core.testing.compose

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainLooperWaitTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun stateSetByAMainLooperTask_isSeenBeforeTheTimeout() {
        var posted = false
        Handler(Looper.getMainLooper()).post { posted = true }

        compose.waitRunningMain(1_000) { posted }
    }
}
