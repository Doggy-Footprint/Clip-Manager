package com.doggy.clip_manager.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.feature.editor.engine.CopyBlock
import com.doggy.clip_manager.feature.editor.engine.CopyContainer
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict
import com.doggy.clip_manager.feature.editor.engine.StreamCopy
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.feature.editor.engine.UnreadableSource
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SEC = 1_000_000L
private const val HOUR = 3_600 * SEC
private const val CLIP_PATH = "/sdcard/test/clip.mp4"
private const val PANEL_TAG = "editorToolPanel"
private const val BAR_TAG = "trimBar"
private const val DRAG_MS = 400L
private const val PANEL_HEIGHT_DP = 260
private const val TOUCH_SLOP_US = 700_000f

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-160dpi")
class TrimBarTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun anyClip_showsABoundedRowOfItsFramesUnderTheHandles() {
        var requested: TrimFrameRequest? = null
        showBar(durationUs = 10 * HOUR, frames = { request -> requested = request; ColoredTrimFrames.load(request) })

        rule.onAllNodesWithTag(TRIM_FRAME_TAG, useUnmergedTree = true).assertCountEquals(7)
        assertEquals(CLIP_PATH to 10 * HOUR, requested?.let { it.path to it.durationUs })
        rule.onNodeWithTag(BAR_TAG).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun draggingAHandleAcrossTheFrames_movesThatEndOfTheSelection() {
        var range by mutableStateOf(TimeRange(0L, 10 * SEC))
        showBar(durationUs = 10 * SEC, range = { range }, onRangeChange = { start, end -> range = TimeRange(start, end) })

        rule.onNodeWithTag(BAR_TAG).performTouchInput { swipe(Offset(8f, centerY), Offset(width / 2f, centerY), DRAG_MS) }
        val afterStart = rule.runOnIdle { range }
        rule.onNodeWithTag(BAR_TAG).performTouchInput { swipe(Offset(width - 8f, centerY), Offset(width * 0.75f, centerY), DRAG_MS) }
        val afterEnd = rule.runOnIdle { range }

        assertEquals(5_000_000f, afterStart.startUs.toFloat(), TOUCH_SLOP_US)
        assertEquals(10 * SEC, afterStart.endUs)
        assertEquals(afterStart.startUs, afterEnd.startUs)
        assertEquals(7_500_000f, afterEnd.endUs.toFloat(), TOUCH_SLOP_US)
    }

    @Test
    fun leavingTheEditor_stopsDecodingFrames() {
        var shown by mutableStateOf(true)
        var decoding = false
        val endless = TrimFrames {
            flow {
                decoding = true
                try {
                    awaitCancellation()
                } finally {
                    decoding = false
                }
            }
        }
        rule.setContent {
            WithEditorSources(frames = endless) {
                if (shown) TrimBar(CLIP_PATH, TimeRange(0L, 10 * SEC), 10 * SEC) { _, _ -> }
            }
        }
        rule.waitForIdle()
        val whileShown = decoding

        shown = false
        rule.waitForIdle()

        assertTrue(whileShown)
        assertEquals(false, decoding)
    }

    @Test
    fun aRangeFromThePlayerOnAPhone_showsTheFramesAndTheWebmNote() {
        val viewModel = editorWith(ClipRange(3 * SEC, 7 * SEC), CutMode.FAST)

        capturePanel("phoneLosslessWebm", viewModel, StreamCopy.Possible(CopyContainer.WEBM))

        rule.onNodeWithText("구간 0:03 ~ 0:07").assertExists()
        rule.onNodeWithText("다시 인코딩하지 않고 webm 파일로 저장합니다. 시작이 조금 앞당겨질 수 있습니다.").assertExists()
        rule.onNodeWithText("내보내기").assertIsEnabled()
    }

    @Test
    fun aFileThatCannotBeCutLosslessly_saysWhyAndCannotBeExportedThatWay() {
        val viewModel = editorWith(ClipRange(3 * SEC, 7 * SEC), CutMode.FAST)

        capturePanel("phoneLosslessBlocked", viewModel, StreamCopy.Blocked(CopyBlock.Audio("audio/mpeg")))

        rule.onNodeWithText("화질 그대로 자를 수 없는 파일입니다 (음성 MP3). '정확하게'를 고르세요.").assertExists()
        rule.onNodeWithText("내보내기").assertIsNotEnabled()

        rule.runOnIdle { viewModel.chooseCutMode(CutMode.PRECISE) }

        rule.onNodeWithText("음성 MP3", substring = true).assertDoesNotExist()
        rule.onNodeWithText("내보내기").assertIsEnabled()
    }

    @Test
    fun aFileThisDeviceCannotRead_saysSoAndCannotBeExportedInAnyMode() {
        val viewModel = editorWith(ClipRange(3 * SEC, 7 * SEC), CutMode.FAST)
        showPanel(viewModel, UnreadableSource)

        CutMode.entries.forEach { mode ->
            rule.runOnIdle { viewModel.chooseCutMode(mode) }

            rule.onNodeWithText("이 기기에서 읽지 못하는 영상이라 편집할 수 없습니다").assertExists()
            rule.onNodeWithText("내보내기").assertIsNotEnabled()
        }
    }

    @Test
    fun anEffectOnALosslessCut_saysTheClipIsEncodedAgain() {
        val viewModel = editorWith(ClipRange(3 * SEC, 7 * SEC), CutMode.FAST)
        viewModel.addFlip(horizontal = true, vertical = false)

        showPanel(viewModel, StreamCopy.Blocked(CopyBlock.SeveralAudioTracks))

        rule.onNodeWithText("넣은 효과가 있어 다시 인코딩합니다").assertExists()
        rule.onNodeWithText("내보내기").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-160dpi")
    fun theFullscreenPanelOnALandscapeTablet_spreadsTheFramesOverItsWidth() {
        val viewModel = editorWith(ClipRange(2 * SEC, 8 * SEC), CutMode.PRECISE)

        capturePanel("tabletPrecise", viewModel, StreamCopy.Possible(CopyContainer.MP4))

        rule.onAllNodesWithTag(TRIM_FRAME_TAG, useUnmergedTree = true).assertCountEquals(MAX_TRIM_FRAMES)
    }

    private fun editorWith(range: ClipRange, mode: CutMode): EditorViewModel =
        EditorViewModel(SavedStateHandle()).apply {
            begin(CLIP_PATH, 10 * SEC, range)
            chooseCutMode(mode)
        }

    private fun showBar(
        durationUs: Long,
        range: () -> TimeRange = { TimeRange(0L, durationUs) },
        frames: TrimFrames = ColoredTrimFrames,
        onRangeChange: (Long, Long) -> Unit = { _, _ -> },
    ) {
        rule.setContent {
            WithEditorSources(frames = frames) {
                Box(Modifier.testTag(BAR_TAG)) { TrimBar(CLIP_PATH, range(), durationUs, onRangeChange) }
            }
        }
    }

    private fun showPanel(viewModel: EditorViewModel, verdict: SourceVerdict, modifier: Modifier = Modifier) {
        rule.setContent {
            WithEditorSources(frames = ColoredTrimFrames, verdict = verdict) {
                Box(Modifier.fillMaxSize().background(colorResource(R.color.feature_editor_background))) {
                    EditorToolPanel(viewModel, emptyList(), modifier.fillMaxWidth().testTag(PANEL_TAG))
                }
            }
        }
    }

    private fun capturePanel(name: String, viewModel: EditorViewModel, verdict: SourceVerdict) {
        showPanel(viewModel, verdict, Modifier.height(PANEL_HEIGHT_DP.dp))
        rule.onNodeWithTag(PANEL_TAG).captureRoboImage("src/test/screenshots/TrimBar_$name.png")
    }
}
