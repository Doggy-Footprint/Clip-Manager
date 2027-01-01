package com.doggy.clip_manager.core.testing.compose

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ActivityScenario
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PIECES = 3_000
private const val TIMEOUT_MS = 30_000L
private const val STEPS = 20

internal class BackgroundWork {
    private val resumedOn = Collections.synchronizedList(mutableListOf<Thread>())

    @Composable
    fun Content() = LaunchedEffect(Unit) {
        repeat(PIECES) {
            launch {
                withContext(Dispatchers.IO) { Thread.yield() }
                resumedOn += Thread.currentThread()
            }
        }
    }

    fun assertEveryPieceResumedOnTheMainThread(compose: ComposeTestRule) {
        compose.waitRunningMain(TIMEOUT_MS) { resumedOn.size == PIECES }
        val main = compose.runOnUiThread { Thread.currentThread() }
        assertEquals("pieces resumed off the main thread", 0, resumedOn.count { it !== main })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContentRuleMainThreadTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun effectsWaitingForBackgroundWork_resumeOnTheMainThread() {
        val work = BackgroundWork()
        compose.setContent { work.Content() }

        work.assertEveryPieceResumedOnTheMainThread(compose)
    }

    @Test
    fun effectsThatStartEachOther_haveAllRunOnceTheScreenIsIdle() {
        var step by mutableIntStateOf(0)
        compose.setContent { LaunchedEffect(step) { if (step < STEPS) step++ } }

        assertEquals(STEPS, step)

        step = 0
        compose.waitForIdle()
        assertEquals(STEPS, step)
    }

    @Test
    fun anEffectThatIsNotDueYet_waitsForTheClock() {
        var shown by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(Unit) {
                shown = 1
                delay(1_000)
                shown = 2
            }
        }
        compose.waitForIdle()
        assertEquals(1, shown)

        compose.mainClock.advanceTimeBy(1_100)
        assertEquals(2, shown)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActivityRuleMainThreadTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun effectsWaitingForBackgroundWork_resumeOnTheMainThread() {
        val work = BackgroundWork()
        compose.setContent { work.Content() }

        work.assertEveryPieceResumedOnTheMainThread(compose)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmptyRuleMainThreadTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun effectsWaitingForBackgroundWork_resumeOnTheMainThread() {
        val work = BackgroundWork()
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { work.Content() } }

            work.assertEveryPieceResumedOnTheMainThread(compose)
        }
    }
}
