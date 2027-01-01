package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.ImageOverlay
import com.doggy.clip_manager.feature.editor.engine.OverlayTransform
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.feature.editor.engine.TextOverlayStyle
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.model.ImageSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEC = 1_000_000L

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorStateRestoreTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun restoredFrom(handle: SavedStateHandle) = EditorViewModel(copySavedStateHandle(handle))

    private fun assertFullyRestored(original: EditorViewModel, restored: EditorViewModel) {
        assertEquals(original.editing, restored.editing)
        assertEquals(original.path, restored.path)
        assertEquals(original.durationUs, restored.durationUs)
        assertEquals(original.selection, restored.selection)
        assertEquals(original.cutMode, restored.cutMode)
        assertEquals(original.ratioPreset, restored.ratioPreset)
        assertEquals(original.frameMode, restored.frameMode)
        assertEquals(original.flips, restored.flips)
        assertEquals(original.speeds, restored.speeds)
        assertEquals(original.removeAudio, restored.removeAudio)
        assertEquals(original.turn, restored.turn)
        assertEquals(original.overlays.value, restored.overlays.value)
        assertEquals(original.stowedOverlayIds, restored.stowedOverlayIds)
        assertEquals(original.selectedOverlayId, restored.selectedOverlayId)
        assertEquals(original.fullscreen, restored.fullscreen)
        assertEquals(original.exportSpec(), restored.exportSpec())
    }

    @Test
    fun restore_editingAndPathNonDefaultAreRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_durationUsNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 20 * SEC)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_selectionNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.setSelection(2 * SEC, 8 * SEC)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_cutModeNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.chooseCutMode(CutMode.FAST)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_ratioPresetNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.chooseRatio(RatioPreset.WIDE)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_frameModeNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.chooseFrameMode(FrameMode.FIT)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_flipsNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.setSelection(0L, 4 * SEC)
        original.addFlip(horizontal = true, vertical = false)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_speedsNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.setSelection(0L, 4 * SEC)
        original.addSpeed(1.5f)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_removeAudioNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.chooseRemoveAudio(true)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_turnNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.turnRight()

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_overlaysNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.addTextOverlay("hello")

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_stowedOverlayIdsNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.addTextOverlay("hello")
        original.stow(original.overlays.value.first().id)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_selectedOverlayIdNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.addTextOverlay("hello")
        original.select(original.overlays.value.first().id)

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_fullscreenNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.toggleFullscreen()

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
    }

    @Test
    fun restore_everyTextOverlayStyleFieldNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.addTextOverlay("hello")
        val overlay = original.overlays.value.first() as TextOverlay
        val nonDefaultStyle = TextOverlayStyle(
            positionX = 0.2f,
            positionY = 0.3f,
            fontSizePt = 30f,
            colorArgb = 0xff000000,
            backgroundArgb = 0x80112233,
            centerAligned = false,
        )
        original.update(overlay.copy(text = "hi", style = nonDefaultStyle))

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
        assertEquals(nonDefaultStyle, (restored.overlays.value.first() as TextOverlay).style)
    }

    @Test
    fun restore_aTextOverlayWhoseTextWasClearedIsRestoredWithEmptyText() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        val overlay = original.addTextOverlay("hello")
        original.update(overlay.copy(text = ""))

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
        assertEquals(listOf(""), restored.overlays.value.map { (it as TextOverlay).text })
    }

    @Test
    fun restore_everyImageOverlayTransformFieldNonDefaultIsRestored() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)
        original.begin("/a.mp4", 10 * SEC)
        original.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val overlay = original.overlays.value.first() as ImageOverlay
        val nonDefaultTransform = OverlayTransform(
            positionX = 0.1f,
            positionY = 0.2f,
            scale = 2f,
            alpha = 0.5f,
            rotationDegrees = 45f,
        )
        original.update(overlay.copy(transform = nonDefaultTransform))

        val restored = restoredFrom(handle)

        assertFullyRestored(original, restored)
        assertEquals(nonDefaultTransform, (restored.overlays.value.first() as ImageOverlay).transform)
    }

    @Test
    fun toggleFullscreen_twoTogglesReturnToFalseAndRestoreKeepsIt() {
        val handle = SavedStateHandle()
        val original = EditorViewModel(handle)

        original.toggleFullscreen()
        assertEquals(true, original.fullscreen)
        original.toggleFullscreen()

        assertFalse(original.fullscreen)
        val restored = restoredFrom(handle)
        assertFalse(restored.fullscreen)
        assertFullyRestored(original, restored)
    }
}
