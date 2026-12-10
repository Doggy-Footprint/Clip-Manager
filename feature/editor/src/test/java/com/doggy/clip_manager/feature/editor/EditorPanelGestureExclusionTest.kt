package com.doggy.clip_manager.feature.editor

import android.graphics.Rect
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CLIP_DURATION_US = 10_000_000L
private const val SELECTION_SPEED_AND_FLIP_THUMBS_PLUS_THREE_TEXT_SLIDERS = 9
private const val SELECTION_SPEED_FLIP_AND_THREE_TEXT_SLIDERS = 6
private const val PANEL_HEIGHT_DP = 260
private const val PANEL_SCROLL_STEP_PX = 37f
private const val PANEL_SCROLL_STEPS = 24
private const val DRAG_PX = 60f
private const val DRAG_MS = 200L
private const val STRIP_PROBE_PX = 4

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w640dp-h1600dp-160dpi")
class EditorPanelGestureExclusionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun everyPanelSlider_isExcludedFromSystemBackGestures() {
        val viewModel = editedClip()
        val host = showPanel(viewModel, Modifier.fillMaxSize())

        val pressPoints = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .fetchSemanticsNodes()
            .map { it.boundsInRoot.center }
        val excluded = rule.runOnIdle { host.systemGestureExclusionRects.toList() }

        assertEquals(SELECTION_SPEED_AND_FLIP_THUMBS_PLUS_THREE_TEXT_SLIDERS, pressPoints.size)
        assertEquals(
            emptyList<Offset>(),
            pressPoints.filter { point -> excluded.none { it.contains(point.x.roundToInt(), point.y.roundToInt()) } },
        )
    }

    @Test
    fun aTouchDownThatMovesAPanelSlider_startsInsideAnExclusionRect() {
        val viewModel = editedClip()
        val host = showPanel(viewModel, Modifier.fillMaxSize())
        val excluded = rule.runOnIdle { host.systemGestureExclusionRects.toList() }
        val width = rule.onRoot().fetchSemanticsNode().size.width

        val movedButNotExcluded = excluded.flatMap { edgeProbes(it, width) }.distinct().filter { start ->
            val before = sliderValues(viewModel)
            val inward = if (start.x < width / 2f) DRAG_PX else -DRAG_PX
            rule.onRoot().performTouchInput { swipe(start, start + Offset(inward, 0f), DRAG_MS) }
            rule.waitForIdle()
            sliderValues(viewModel) != before && excluded.none { it.contains(start.x.toInt(), start.y.toInt()) }
        }

        assertEquals(SELECTION_SPEED_FLIP_AND_THREE_TEXT_SLIDERS, excluded.size)
        assertEquals(emptyList<Offset>(), movedButNotExcluded)
    }

    @Test
    fun aSliderScrolledPartlyOrFullyOutOfThePanel_excludesOnlyItsVisiblePart() {
        val viewModel = editedClip()
        val host = showPanel(viewModel, Modifier.height(PANEL_HEIGHT_DP.dp))
        val panel = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy))
        val panelBounds = panel.fetchSemanticsNode().boundsInRoot.let {
            Rect(it.left.roundToInt(), it.top.roundToInt(), it.right.roundToInt(), it.bottom.roundToInt())
        }

        val outsideThePanel = (0..PANEL_SCROLL_STEPS).flatMap { step ->
            if (step > 0) panel.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> scrollBy(0f, PANEL_SCROLL_STEP_PX) }
            rule.runOnIdle { host.systemGestureExclusionRects.toList() }.filterNot { panelBounds.contains(it) }
        }

        assertEquals(emptyList<Rect>(), outsideThePanel)
    }

    private fun editedClip(): EditorViewModel =
        EditorViewModel(SavedStateHandle()).apply {
            begin("/sdcard/test/clip.mp4", CLIP_DURATION_US)
            addSpeed(1.5f)
            addFlip(horizontal = true, vertical = false)
            addTextOverlay("Caption")
        }

    private fun showPanel(viewModel: EditorViewModel, modifier: Modifier): View {
        lateinit var host: View
        rule.setContent {
            host = LocalView.current
            val overlays by viewModel.overlays.collectAsState()
            ClipTheme(darkTheme = true) {
                EditorToolPanel(viewModel = viewModel, overlays = overlays, modifier = modifier)
            }
        }
        rule.waitForIdle()
        return host
    }

    private fun sliderValues(viewModel: EditorViewModel): List<Any> =
        listOf(viewModel.selection, viewModel.speeds, viewModel.flips, viewModel.overlays.value)

    private fun edgeProbes(rect: Rect, width: Int): List<Offset> {
        val middleY = rect.exactCenterY().toInt()
        val nearLeft = rect.left + 10
        val nearRight = rect.right - 10
        val acrossLeftAndRightEdges = listOf(
            0, rect.left - STRIP_PROBE_PX, rect.left - 1, rect.left,
            rect.right - 1, rect.right, rect.right + 1, rect.right + STRIP_PROBE_PX, width - 1,
        ).map { x -> Offset(x.toFloat(), middleY.toFloat()) }
        val acrossTopAndBottomEdges = listOf(rect.top - 1, rect.top, rect.bottom - 1, rect.bottom, rect.bottom + 1)
            .flatMap { y -> listOf(Offset(nearLeft.toFloat(), y.toFloat()), Offset(nearRight.toFloat(), y.toFloat())) }
        return (acrossLeftAndRightEdges + acrossTopAndBottomEdges).filter { it.x >= 0f && it.x < width }
    }
}
