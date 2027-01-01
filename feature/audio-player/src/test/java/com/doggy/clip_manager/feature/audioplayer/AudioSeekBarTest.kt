package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp-160dpi")
class AudioSeekBarTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun labels_showElapsedAndTotal() {
        rule.setPane(pausedPane)

        rule.onNodeWithTag(ELAPSED_TIME_TAG).assertTextEquals("1:05")
        rule.onNodeWithTag(TOTAL_TIME_TAG).assertTextEquals("3:05")
    }

    @Test
    fun hourLongTrack_labelsIncludeHours() {
        rule.setPane(pausedPane.copy(playback = PlaybackState.Paused(3_723_000), positionMs = 3_600_000))

        rule.onNodeWithTag(ELAPSED_TIME_TAG).assertTextEquals("01:00:00")
        rule.onNodeWithTag(TOTAL_TIME_TAG).assertTextEquals("01:02:03")
    }

    @Test
    fun preparing_showsZeroAndDisablesTheSlider() {
        rule.setPane(pausedPane.copy(playback = PlaybackState.Preparing, positionMs = 0))

        rule.onNodeWithTag(ELAPSED_TIME_TAG).assertTextEquals("0:00")
        rule.onNodeWithTag(TOTAL_TIME_TAG).assertTextEquals("0:00")
        rule.onNodeWithTag(SEEK_SLIDER_TAG).assertIsNotEnabled()
    }

    @Test
    fun aFileThatTakesLongToOpen_saysSo() {
        rule.mainClock.autoAdvance = false
        rule.setPane(pausedPane.copy(playback = PlaybackState.Preparing, positionMs = 0))
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithContentDescription("여는 중").assertDoesNotExist()

        rule.mainClock.advanceTimeBy(1_000)

        rule.onNodeWithContentDescription("여는 중").assertExists()
    }

    @Test
    fun dragging_showsTheTargetTimeAndSeeksOnlyOnRelease() {
        val controls = RecordingControls()
        rule.setPane(pausedPane, controls)

        rule.onNodeWithTag(SEEK_SLIDER_TAG).performTouchInput {
            down(center)
            moveBy(Offset(width.toFloat(), 0f))
        }
        rule.onNodeWithTag(ELAPSED_TIME_TAG).assertTextEquals("3:05")
        assertEquals(emptyList<Long>(), controls.seeks)

        rule.onNodeWithTag(SEEK_SLIDER_TAG).performTouchInput { up() }
        rule.waitRunningMain(5_000) { controls.seeks.isNotEmpty() }
        assertEquals(listOf(185_000L), controls.seeks)
    }
}
