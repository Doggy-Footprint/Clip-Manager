package com.doggy.clip_manager.feature.editor

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w640dp-h1600dp-160dpi")
class EditorPanelGestureExclusionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun everyPanelSlider_isExcludedFromSystemBackGestures() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/sdcard/test/clip.mp4", CLIP_DURATION_US)
        viewModel.addSpeed(1.5f)
        viewModel.addFlip(horizontal = true, vertical = false)
        viewModel.addTextOverlay("Caption")
        lateinit var host: View
        rule.setContent {
            host = LocalView.current
            val overlays by viewModel.overlays.collectAsState()
            ClipTheme(darkTheme = true) {
                EditorToolPanel(viewModel = viewModel, overlays = overlays, modifier = Modifier.fillMaxSize())
            }
        }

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
}
