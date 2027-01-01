package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.QuarterTurn
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEC = 1_000_000L

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun exportSpec_handsTheSelectionAndOverlaysToTheExportSpec() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(1 * SEC, 5 * SEC)
        viewModel.chooseCutMode(CutMode.FAST)
        viewModel.addTextOverlay("hello")

        val spec = requireNotNull(viewModel.exportSpec())

        assertEquals("/in.mp4", spec.inputPath)
        assertEquals(listOf(TimeRange(1 * SEC, 5 * SEC)), spec.keepRanges)
        assertEquals(CutMode.FAST, spec.cutMode)
        assertEquals(listOf(TimeRange(0L, 4 * SEC)), spec.effects.overlays.map { it.range })
    }

    @Test
    fun begin_onAnotherClip_keepsItsSoundAndDirectionAgain() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.chooseRemoveAudio(true)
        viewModel.turnRight()

        viewModel.begin("/in.mp4", 10 * SEC)
        val reopened = viewModel.exportSpec()
        viewModel.begin("/other.mp4", 10 * SEC)

        assertEquals(true to QuarterTurn.RIGHT, reopened?.let { it.removeAudio to it.turn })
        assertEquals(false to QuarterTurn.NONE, viewModel.exportSpec()?.let { it.removeAudio to it.turn })
    }

    @Test
    fun exportSpec_isNullWithoutAnInput() {
        assertNull(EditorViewModel(SavedStateHandle()).exportSpec())
    }

    @Test
    fun update_clearingTheTextOfATextOverlay_keepsTheEmptyText() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        val overlay = viewModel.addTextOverlay("hello")

        viewModel.update(overlay.copy(text = ""))

        assertEquals(listOf(""), viewModel.overlays.value.map { (it as TextOverlay).text })
    }

    @Test
    fun exportSpec_leavesOutTextOverlaysWhoseTextIsBlank() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addTextOverlay("keep")
        val cleared = viewModel.addTextOverlay("drop")
        viewModel.update(cleared.copy(text = ""))

        val spec = requireNotNull(viewModel.exportSpec())

        assertEquals(listOf("keep"), spec.effects.overlays.map { (it as TextOverlay).text })
    }

    @Test
    fun addTextOverlay_theDefaultTextIsNotBlank() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertTrue(context.getString(R.string.feature_editor_text_default).isNotBlank())
    }

    @Test
    fun begin_withARangeFromThePlayer_startsWithThatSelection() {
        val viewModel = EditorViewModel(SavedStateHandle())

        viewModel.begin("/in.mp4", 10 * SEC, ClipRange(2 * SEC, 6 * SEC))

        assertEquals(TimeRange(2 * SEC, 6 * SEC), viewModel.selection)
    }

    @Test
    fun begin_withoutARange_selectsTheWholeClip() {
        val viewModel = EditorViewModel(SavedStateHandle())

        viewModel.begin("/in.mp4", 10 * SEC, range = null)

        assertEquals(TimeRange(0L, 10 * SEC), viewModel.selection)
    }

    @Test
    fun begin_withARangePastTheEnd_isCutToTheClip() {
        val viewModel = EditorViewModel(SavedStateHandle())

        viewModel.begin("/in.mp4", 10 * SEC, ClipRange(8 * SEC, 30 * SEC))

        assertEquals(TimeRange(8 * SEC, 10 * SEC), viewModel.selection)
    }

    @Test
    fun begin_againOnTheSameClip_takesANewRangeButKeepsTheEditWithoutOne() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addTextOverlay("hello")
        viewModel.setSelection(1 * SEC, 5 * SEC)
        viewModel.end()

        viewModel.begin("/in.mp4", 10 * SEC)
        val reopened = viewModel.selection
        viewModel.begin("/in.mp4", 10 * SEC, ClipRange(3 * SEC, 4 * SEC))

        assertEquals(TimeRange(1 * SEC, 5 * SEC), reopened)
        assertEquals(TimeRange(3 * SEC, 4 * SEC), viewModel.selection)
        assertEquals(1, viewModel.overlays.value.size)
    }
}
