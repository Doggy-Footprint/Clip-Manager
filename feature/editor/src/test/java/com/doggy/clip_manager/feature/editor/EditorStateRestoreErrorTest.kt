package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.QuarterTurn
import com.doggy.clip_manager.feature.editor.engine.TimeRange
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
class EditorStateRestoreErrorTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun constructor_anEmptyHandleStartsAtEveryDefault() {
        val viewModel = EditorViewModel(SavedStateHandle())

        assertFalse(viewModel.editing)
        assertNull(viewModel.path)
        assertEquals(0L, viewModel.durationUs)
        assertEquals(TimeRange(0L, 0L), viewModel.selection)
        assertEquals(CutMode.PRECISE, viewModel.cutMode)
        assertTrue(viewModel.overlays.value.isEmpty())
        assertTrue(viewModel.stowedOverlayIds.isEmpty())
        assertNull(viewModel.selectedOverlayId)
        assertFalse(viewModel.fullscreen)
        assertTrue(viewModel.flips.isEmpty())
        assertTrue(viewModel.speeds.isEmpty())
        assertFalse(viewModel.removeAudio)
        assertEquals(QuarterTurn.NONE, viewModel.turn)
        assertEquals(RatioPreset.ORIGINAL, viewModel.ratioPreset)
        assertEquals(FrameMode.CROP, viewModel.frameMode)
        assertNull(viewModel.exportSpec())
    }

    @Test
    fun constructor_corruptingAnyStoredKeyLeavesEverySavedFieldOriginalOrDefault() {
        val populatedHandle = SavedStateHandle()
        val populated = EditorViewModel(populatedHandle)
        populated.begin("/a.mp4", 20 * SEC)
        populated.setSelection(2 * SEC, 8 * SEC)
        populated.chooseCutMode(CutMode.FAST)
        populated.chooseRatio(RatioPreset.WIDE)
        populated.chooseFrameMode(FrameMode.FIT)
        populated.addFlip(horizontal = true, vertical = false)
        populated.addSpeed(1.5f)
        populated.chooseRemoveAudio(true)
        populated.turnRight()
        populated.addTextOverlay("hello")
        populated.addImageOverlay(ImageAsset(ImageSource("content://img"), "img"))
        val textId = populated.overlays.value.first().id
        val imageId = populated.overlays.value.last().id
        populated.stow(imageId)
        populated.select(textId)
        populated.toggleFullscreen()

        val originalEditing = populated.editing
        val originalPath = populated.path
        val originalDurationUs = populated.durationUs
        val originalSelection = populated.selection
        val originalCutMode = populated.cutMode
        val originalRatioPreset = populated.ratioPreset
        val originalFrameMode = populated.frameMode
        val originalFlips = populated.flips
        val originalSpeeds = populated.speeds
        val originalOverlays = populated.overlays.value
        val originalStowed = populated.stowedOverlayIds
        val originalSelectedOverlayId = populated.selectedOverlayId
        val originalFullscreen = populated.fullscreen

        val sawOverlaysDefault = booleanArrayOf(false)
        val sawFlipsDefault = booleanArrayOf(false)
        val sawSpeedsDefault = booleanArrayOf(false)
        val sawRatioPresetDefault = booleanArrayOf(false)
        val sawFrameModeDefault = booleanArrayOf(false)
        val sawCutModeDefault = booleanArrayOf(false)

        fun checkCorruption(corruptedValues: Map<String, Any?>, injectedValue: Any?, description: String) {
            val restored = EditorViewModel(SavedStateHandle(corruptedValues))

            fun <T> assertOriginalOrDefault(fieldName: String, actual: T, original: T, default: T) {
                assertTrue(
                    "$description: $fieldName was $actual, expected original ($original) or default ($default)",
                    actual == original || actual == default,
                )
            }

            assertOriginalOrDefault("editing", restored.editing, originalEditing, false)

            assertTrue(
                "$description: path was ${restored.path}, expected original ($originalPath), default (null), " +
                    "or the injected value ($injectedValue)",
                restored.path == originalPath || restored.path == null ||
                    (injectedValue is String && restored.path == injectedValue),
            )

            assertOriginalOrDefault("durationUs", restored.durationUs, originalDurationUs, 0L)

            val selectionDefault = if (restored.path != null && restored.durationUs > 0L) {
                val probe = EditorViewModel(SavedStateHandle())
                probe.begin(restored.path!!, restored.durationUs)
                probe.selection
            } else {
                TimeRange(0L, 0L)
            }
            assertOriginalOrDefault("selection", restored.selection, originalSelection, selectionDefault)

            assertOriginalOrDefault("cutMode", restored.cutMode, originalCutMode, CutMode.PRECISE)
            assertOriginalOrDefault("ratioPreset", restored.ratioPreset, originalRatioPreset, RatioPreset.ORIGINAL)
            assertOriginalOrDefault("frameMode", restored.frameMode, originalFrameMode, FrameMode.CROP)
            assertOriginalOrDefault("flips", restored.flips, originalFlips, emptyList())
            assertOriginalOrDefault("speeds", restored.speeds, originalSpeeds, emptyList())
            assertOriginalOrDefault("removeAudio", restored.removeAudio, populated.removeAudio, false)
            assertOriginalOrDefault("turn", restored.turn, populated.turn, QuarterTurn.NONE)
            assertOriginalOrDefault("overlays", restored.overlays.value, originalOverlays, emptyList())
            assertOriginalOrDefault("stowedOverlayIds", restored.stowedOverlayIds, originalStowed, emptySet())
            assertOriginalOrDefault("selectedOverlayId", restored.selectedOverlayId, originalSelectedOverlayId, null)
            assertOriginalOrDefault("fullscreen", restored.fullscreen, originalFullscreen, false)

            val restoredOverlayIds = restored.overlays.value.map { it.id }.toSet()
            restored.selectedOverlayId?.let { selectedId ->
                assertTrue(
                    "$description: selectedOverlayId=$selectedId does not exist among restored overlays $restoredOverlayIds",
                    selectedId in restoredOverlayIds,
                )
            }
            restored.stowedOverlayIds.forEach { stowedId ->
                assertTrue(
                    "$description: stowedOverlayIds contains $stowedId which does not exist among restored overlays $restoredOverlayIds",
                    stowedId in restoredOverlayIds,
                )
            }

            val exportSpec = restored.exportSpec()
            if (restored.path != null) {
                assertTrue("$description: exportSpec() was null despite a restored path", exportSpec != null)
                if (exportSpec != null) {
                    assertEquals("$description: exportSpec().cutMode mismatch", restored.cutMode, exportSpec.cutMode)
                }
            }

            if (restored.overlays.value.isEmpty()) sawOverlaysDefault[0] = true
            if (restored.flips.isEmpty()) sawFlipsDefault[0] = true
            if (restored.speeds.isEmpty()) sawSpeedsDefault[0] = true
            if (restored.ratioPreset == RatioPreset.ORIGINAL) sawRatioPresetDefault[0] = true
            if (restored.frameMode == FrameMode.CROP) sawFrameModeDefault[0] = true
            if (restored.cutMode == CutMode.PRECISE) sawCutModeDefault[0] = true
        }

        val allKeys = populatedHandle.keys()
        assertTrue("expected at least one saved key to corrupt", allKeys.isNotEmpty())

        for (corruptedKey in allKeys) {
            val originalValue = populatedHandle.get<Any?>(corruptedKey)

            val garbageValue = "}{garbage"
            val garbageValues = allKeys.associateWith { key -> if (key == corruptedKey) garbageValue else populatedHandle.get<Any?>(key) }
            checkCorruption(garbageValues, garbageValue, "key=$corruptedKey variant=garbageString")

            if (originalValue is String) {
                for (wrongValue in listOf("NOT_A_CONSTANT", "[{}]")) {
                    val wrongValues = allKeys.associateWith { key -> if (key == corruptedKey) wrongValue else populatedHandle.get<Any?>(key) }
                    checkCorruption(wrongValues, wrongValue, "key=$corruptedKey variant=$wrongValue")
                }
            }
        }

        assertTrue("no corruption ever drove overlays to its default; the overlay-storage key(s) were never exercised", sawOverlaysDefault[0])
        assertTrue("no corruption ever drove flips to its default; the flips-storage key(s) were never exercised", sawFlipsDefault[0])
        assertTrue("no corruption ever drove speeds to its default; the speeds-storage key(s) were never exercised", sawSpeedsDefault[0])
        assertTrue("no corruption ever drove ratioPreset to its default; the ratioPreset-storage key was never exercised", sawRatioPresetDefault[0])
        assertTrue("no corruption ever drove frameMode to its default; the frameMode-storage key was never exercised", sawFrameModeDefault[0])
        assertTrue("no corruption ever drove cutMode to its default; the cutMode-storage key was never exercised", sawCutModeDefault[0])
    }

    private fun handleSnapshot(handle: SavedStateHandle): Map<String, Any?> =
        handle.keys().associateWith { key -> handle.get<Any?>(key) }

    private fun rawValuesEqual(a: Any?, b: Any?): Boolean = java.util.Arrays.deepEquals(arrayOf(a), arrayOf(b))

    @Test
    fun constructor_onlyTheDanglingStowedIdIsRemovedWhenOthersStayValid() {
        val handleA = SavedStateHandle()
        val vmA = EditorViewModel(handleA)
        vmA.begin("/a.mp4", 10 * SEC)
        vmA.addTextOverlay("x")
        vmA.addTextOverlay("y")
        vmA.addTextOverlay("z")
        val xId = vmA.overlays.value[0].id
        val yId = vmA.overlays.value[1].id
        val zId = vmA.overlays.value[2].id
        vmA.stow(xId)
        vmA.stow(yId)
        val originalSelection = vmA.selection
        val originalSelectedOverlayId = vmA.selectedOverlayId

        val baseSnapshot = handleSnapshot(handleA)

        val handleRemoveStowed = SavedStateHandle(baseSnapshot)
        EditorViewModel(handleRemoveStowed).remove(yId)
        val afterRemoveStowed = handleSnapshot(handleRemoveStowed)

        val handleRemoveUnstowed = SavedStateHandle(baseSnapshot)
        EditorViewModel(handleRemoveUnstowed).remove(zId)
        val afterRemoveUnstowed = handleSnapshot(handleRemoveUnstowed)

        val changedByStowedRemoval = baseSnapshot.keys.filter { !rawValuesEqual(baseSnapshot[it], afterRemoveStowed[it]) }.toSet()
        val changedByUnstowedRemoval = baseSnapshot.keys.filter { !rawValuesEqual(baseSnapshot[it], afterRemoveUnstowed[it]) }.toSet()
        val stowOnlyKeys = changedByStowedRemoval - changedByUnstowedRemoval

        assertTrue(
            "could not key-agnostically isolate the stow-storage key(s): removing a stowed overlay " +
                "($yId) and removing an unstowed overlay ($zId) changed the exact same key set " +
                "($changedByStowedRemoval); overlays and stow may share a single storage key that " +
                "this differencing technique cannot disentangle without guessing a key name",
            stowOnlyKeys.isNotEmpty(),
        )

        val danglingStowMap = afterRemoveStowed.toMutableMap()
        for (key in stowOnlyKeys) {
            danglingStowMap[key] = baseSnapshot[key]
        }

        val restored = EditorViewModel(SavedStateHandle(danglingStowMap))

        assertEquals(setOf(xId, zId), restored.overlays.value.map { it.id }.toSet())
        assertEquals(
            "only the dangling id (y=$yId) should be dropped from stowedOverlayIds, the valid id " +
                "(x=$xId) must stay — a whole-set clear would wrongly produce an empty set here",
            setOf(xId),
            restored.stowedOverlayIds,
        )
        assertEquals(
            "selectedOverlayId names z=$zId, which isn't dangling, so it must be unaffected by the " +
                "manufactured x/y-only overlays/stow disagreement",
            originalSelectedOverlayId,
            restored.selectedOverlayId,
        )
        assertEquals(originalSelection, restored.selection)
    }
}
