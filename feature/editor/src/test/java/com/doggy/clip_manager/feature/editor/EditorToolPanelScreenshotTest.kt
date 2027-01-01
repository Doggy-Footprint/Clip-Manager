package com.doggy.clip_manager.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.model.ImageSource
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.EditJob
import com.doggy.clip_manager.feature.editor.engine.EditJobs
import com.doggy.clip_manager.feature.editor.engine.EditSpec
import com.doggy.clip_manager.feature.editor.engine.EditState
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.SlowState
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SEC = 1_000_000L
private const val CLIP_PATH = "/sdcard/test/clip.mp4"
private const val PANEL_TAG = "editorToolPanel"

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h1600dp-160dpi")
class EditorToolPanelScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @After
    fun clearExportJob() {
        EditJobs.setCurrent(null)
    }

    @Test
    fun newClip_showsDefaultChoicesWithFrameModesDisabledAndIdleExport() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin(CLIP_PATH, 10 * SEC)

        capture("newClip", viewModel)

        rule.onNodeWithText("채우기").assertIsNotEnabled()
        rule.onNodeWithText("내보내기").assertIsEnabled()
    }

    @Test
    fun selectedTextOverlay_showsItsStyleControlsBelowItsRow() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin(CLIP_PATH, 10 * SEC)
        viewModel.chooseRatio(RatioPreset.SQUARE)
        viewModel.chooseFrameMode(FrameMode.FIT)
        viewModel.setSelection(1 * SEC, 4 * SEC)
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        viewModel.setSelection(2 * SEC, 6 * SEC)
        val text = viewModel.addTextOverlay("Hello")
        viewModel.update(
            text.copy(
                style = text.style.copy(
                    fontSizePt = 40f,
                    positionX = 0.25f,
                    positionY = 0.75f,
                    colorArgb = TEXT_PALETTE[2],
                    backgroundArgb = backgroundOf(TEXT_PALETTE[6]),
                    centerAligned = false,
                ),
            ),
        )

        capture("selectedTextOverlay", viewModel)

        rule.onNodeWithText("이미지 (0:01~0:04)").assertExists()
        rule.onNodeWithText("Hello").assertExists()
        rule.onNodeWithText("글자색").assertExists()
        rule.onNodeWithText("채우기").assertIsEnabled()
    }

    @Test
    fun unselectedTextOverlay_showsOnlyItsRowWithoutStyleControls() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin(CLIP_PATH, 10 * SEC)
        viewModel.addTextOverlay("Caption")
        viewModel.select(null)

        capture("unselectedTextOverlay", viewModel)

        rule.onNodeWithText("텍스트 \"Caption\" (0:00~0:10)").assertExists()
        rule.onNodeWithText("글자색").assertDoesNotExist()
    }

    @Test
    fun speedAndFlipRanges_eachShowARowWithItsOwnRangeSlider() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin(CLIP_PATH, 10 * SEC)
        viewModel.chooseCutMode(CutMode.FAST)
        viewModel.toggleFullscreen()
        viewModel.setSelection(1 * SEC, 3 * SEC)
        viewModel.addSpeed(1.5f)
        viewModel.setSelection(5 * SEC, 8 * SEC)
        viewModel.addSpeed(0.5f)
        viewModel.addFlip(horizontal = true, vertical = true)

        capture("speedAndFlipRanges", viewModel)

        rule.onNodeWithText("1.50x (0:01~0:03)").assertExists()
        rule.onNodeWithText("0.50x (0:05~0:08)").assertExists()
        rule.onNodeWithText("0:05~0:08").assertExists()
        rule.onNodeWithContentDescription("전체화면 종료").assertExists()
    }

    @Test
    fun runningExport_showsProgressAndStallWarningAndDisablesExport() {
        EditJobs.setCurrent(FixedStateJob(EditState.Running(progress = 0.42f, slowState = SlowState.STALLED)))
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin(CLIP_PATH, 10 * SEC)

        capture("runningExport", viewModel)

        rule.onNodeWithText("내보내는 중 42%").assertExists()
        rule.onNodeWithText("진행이 멈춘 것으로 보입니다").assertExists()
        rule.onNodeWithText("내보내기").assertIsNotEnabled()
    }

    @Test
    fun runningExport_canBeStopped() {
        val job = FixedStateJob(EditState.Running(progress = 0.1f, slowState = SlowState.NORMAL))
        EditJobs.setCurrent(job)
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel)

        rule.onNodeWithText("멈추기").performClick()

        assertTrue(job.cancelled)
    }

    @Test
    fun finishedExport_saysWhereItIsAndOpensIt() {
        EditJobs.setCurrent(FixedStateJob(EditState.Completed("/sdcard/DCIM/Camera/clip_edit.mp4", elapsedMs = 5)))
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        val opened = mutableListOf<String>()
        show(viewModel) { opened += it }

        rule.onNodeWithText("‘Camera’ 폴더에 clip_edit.mp4 파일로 저장했습니다").assertExists()
        rule.onNodeWithText("열기").performClick()

        assertEquals(listOf("/sdcard/DCIM/Camera/clip_edit.mp4"), opened)
    }

    @Test
    fun theExportButton_isInViewInAPanelTooShortForTheTools() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel, height = 260.dp)

        rule.onNodeWithText("내보내기").assertIsDisplayed().assertHeightIsAtLeast(40.dp)
        rule.onNodeWithText("반전 추가").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("내보내기").assertIsDisplayed()
    }

    @Test
    fun removingTheSound_isOneSwitchThatTheExportFollows() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel)

        rule.onNodeWithText("소리 없애기").assertIsOff().assertHeightIsAtLeast(48.dp).performClick().assertIsOn()

        assertEquals(true, viewModel.exportSpec()?.removeAudio)
    }

    @Test
    fun aClipWithoutSound_showsTheSoundSwitchOffAndDisabledAndSaysWhy() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel, source = sourceOf("clip.mp4", "video/avc"))

        rule.onNodeWithText("소리 없애기").assertIsOff().assertIsNotEnabled()
        rule.onNodeWithText("소리가 없는 영상입니다").assertExists()
    }

    @Test
    fun aClipStillBeingRead_keepsTheSoundSwitchDisabled() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel, source = null)

        rule.onNodeWithText("소리 없애기").assertIsNotEnabled()
        rule.onNodeWithText("소리가 없는 영상입니다").assertDoesNotExist()
    }

    @Test
    fun soundThatBlocksALosslessCut_stopsBlockingOnceItIsRemoved() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply {
            begin(CLIP_PATH, 10 * SEC)
            chooseCutMode(CutMode.FAST)
        }
        show(viewModel, source = sourceOf("clip.mp4", "video/avc", "audio/mpeg"))
        rule.onNodeWithText("내보내기").assertIsNotEnabled()

        rule.onNodeWithText("소리 없애기").performClick()

        rule.onNodeWithText("다시 인코딩하지 않고 mp4 파일로 저장합니다", substring = true).assertExists()
        rule.onNodeWithText("내보내기").assertIsEnabled()
    }

    @Test
    fun turning_goesRoundInQuarterTurnsAndSaysWhereItIs() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel)
        rule.onNodeWithText("회전 없음").assertExists()

        listOf("오른쪽으로 90° 회전", "180° 회전", "왼쪽으로 90° 회전", "회전 없음").forEach { shown ->
            rule.onNodeWithText("90° 돌리기").performClick()

            rule.onNodeWithText(shown).assertExists()
        }
    }

    @Test
    fun aTurnedWebm_saysThatItIsEncodedAgain() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply {
            begin(CLIP_PATH, 10 * SEC)
            chooseCutMode(CutMode.FAST)
            turnRight()
        }
        show(viewModel, source = sourceOf("clip.webm", "video/x-vnd.on2.vp9", "audio/opus"))

        rule.onNodeWithText("이 형식은 돌린 방향을 담지 못해 다시 인코딩합니다").assertExists()
        rule.onNodeWithText("내보내기").assertIsEnabled()
    }

    @Test
    fun theTopOfThePanel_namesTheFileAndEndsTheEditing() {
        val viewModel = EditorViewModel(SavedStateHandle()).apply { begin(CLIP_PATH, 10 * SEC) }
        show(viewModel)

        rule.onNodeWithText("clip.mp4").assertExists()
        rule.onNodeWithContentDescription("편집 그만두기").performClick()

        assertFalse(viewModel.editing)
    }

    private fun capture(name: String, viewModel: EditorViewModel) {
        show(viewModel)
        rule.onNodeWithTag(PANEL_TAG).captureRoboImage("src/test/screenshots/EditorToolPanel_$name.png")
    }

    private fun show(viewModel: EditorViewModel, height: Dp = Dp.Unspecified, source: SourceVerdict? = AacMp4, onOpen: (String) -> Unit = {}) {
        rule.setContent {
            val overlays by viewModel.overlays.collectAsState()
            WithEditorSources(source = source) {
                Box(Modifier.fillMaxSize().background(colorResource(R.color.feature_editor_background))) {
                    EditorToolPanel(
                        viewModel = viewModel,
                        overlays = overlays,
                        onOpen = onOpen,
                        modifier = Modifier.fillMaxWidth().height(height).testTag(PANEL_TAG),
                    )
                }
            }
        }
    }

    private class FixedStateJob(state: EditState) : EditJob {
        override val id: String = "fixed"
        override val spec: EditSpec = EditSpec(CLIP_PATH, listOf(TimeRange(0L, 10 * SEC)), CutMode.PRECISE)
        override val state: StateFlow<EditState> = MutableStateFlow(state)
        var cancelled = false
            private set

        override fun cancel() {
            cancelled = true
        }
    }
}
