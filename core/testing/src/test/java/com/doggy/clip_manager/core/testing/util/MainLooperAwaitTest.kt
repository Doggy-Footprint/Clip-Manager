package com.doggy.clip_manager.core.testing.util

import android.os.Handler
import android.os.Looper
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainLooperAwaitTest {

    @Test
    fun stateAMainTaskSetsAfterABackgroundStep_isSeenOnceTheMainLooperRunsIt() {
        val mainThread = Thread.currentThread()
        var ranOn: Thread? = null
        thread {
            Thread.sleep(50)
            Handler(Looper.getMainLooper()).post { ranOn = Thread.currentThread() }
        }

        awaitRunningMain(5_000) { ranOn != null }

        assertEquals(mainThread, ranOn)
    }

    @Test
    fun aConditionThatNeverHolds_failsNamingTheTimeout() {
        val failure = assertThrows(IllegalStateException::class.java) { awaitRunningMain(50) { false } }

        assertEquals("condition not met within 50ms of running the main looper", failure.message)
    }
}
