package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.feature.editor.engine.ImageOverlay
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.model.ImageSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class EditorToolboxViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun newViewModel() = EditorViewModel(SavedStateHandle())

    @Test
    fun stow_obligationV1_normal_case1_addedThenStowedOverlayStaysInOverlaysAndExportSpec() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addTextOverlay("hello")
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val imageId = viewModel.overlays.value.filterIsInstance<ImageOverlay>().first().id

        viewModel.stow(imageId)

        assertEquals(setOf(imageId), viewModel.stowedOverlayIds)
        assertTrue(viewModel.overlays.value.any { it.id == imageId })
        val spec = requireNotNull(viewModel.exportSpec())
        assertTrue(spec.effects.overlays.any { it.id == imageId })
    }

    @Test
    fun stow_obligationV1_normal_case2_stowingTheSelectedOverlayClearsTheSelection() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addTextOverlay("hello")
        val textId = viewModel.overlays.value.first().id
        viewModel.select(textId)
        assertEquals(textId, viewModel.selectedOverlayId)

        viewModel.stow(textId)

        assertNull(viewModel.selectedOverlayId)
    }

    @Test
    fun select_obligationV1_normal_case3_selectingAStowedOverlayIsIgnored() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addTextOverlay("hello")
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val textId = viewModel.overlays.value.filterIsInstance<TextOverlay>().first().id
        val imageId = viewModel.overlays.value.filterIsInstance<ImageOverlay>().first().id
        viewModel.select(textId)
        viewModel.stow(imageId)

        viewModel.select(imageId)

        assertEquals(textId, viewModel.selectedOverlayId)
    }

    @Test
    fun unstow_obligationV1_normal_case4_removesFromToolboxAndSelectsTheOverlay() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val imageId = viewModel.overlays.value.first().id
        viewModel.stow(imageId)

        viewModel.unstow(imageId)

        assertFalse(viewModel.stowedOverlayIds.contains(imageId))
        assertEquals(imageId, viewModel.selectedOverlayId)
    }

    @Test
    fun remove_obligationV1_edge_case5_removingAStowedOverlayDropsItFromOverlaysAndToolbox() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val imageId = viewModel.overlays.value.first().id
        viewModel.stow(imageId)

        viewModel.remove(imageId)

        assertTrue(viewModel.overlays.value.none { it.id == imageId })
        assertFalse(viewModel.stowedOverlayIds.contains(imageId))
    }

    @Test
    fun begin_obligationV1_edge_case6_openingADifferentFileEmptiesTheToolbox() {
        val viewModel = newViewModel()
        viewModel.begin("/a.mp4", 10 * SEC)
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val imageId = viewModel.overlays.value.first().id
        viewModel.stow(imageId)
        assertEquals(setOf(imageId), viewModel.stowedOverlayIds)

        viewModel.begin("/b.mp4", 10 * SEC)

        assertTrue(viewModel.stowedOverlayIds.isEmpty())
    }

    @Test
    fun stow_obligationV1_error_case7_anUnknownIdIsIgnoredWithoutChangingState() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addTextOverlay("hello")
        val textId = viewModel.overlays.value.first().id
        viewModel.select(textId)
        val stowedBefore = viewModel.stowedOverlayIds
        val selectedBefore = viewModel.selectedOverlayId
        val overlaysBefore = viewModel.overlays.value

        viewModel.stow("does-not-exist")

        assertEquals(stowedBefore, viewModel.stowedOverlayIds)
        assertEquals(selectedBefore, viewModel.selectedOverlayId)
        assertEquals(overlaysBefore, viewModel.overlays.value)
    }

    @Test
    fun unstow_obligationV1_error_case7_anUnknownIdIsIgnoredWithoutChangingState() {
        val viewModel = newViewModel()
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val imageId = viewModel.overlays.value.first().id
        viewModel.stow(imageId)
        val stowedBefore = viewModel.stowedOverlayIds
        val selectedBefore = viewModel.selectedOverlayId
        val overlaysBefore = viewModel.overlays.value

        viewModel.unstow("does-not-exist")

        assertEquals(stowedBefore, viewModel.stowedOverlayIds)
        assertEquals(selectedBefore, viewModel.selectedOverlayId)
        assertEquals(overlaysBefore, viewModel.overlays.value)
    }
}
