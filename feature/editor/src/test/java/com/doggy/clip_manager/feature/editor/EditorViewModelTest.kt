package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.feature.editor.engine.TimeRange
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
}
