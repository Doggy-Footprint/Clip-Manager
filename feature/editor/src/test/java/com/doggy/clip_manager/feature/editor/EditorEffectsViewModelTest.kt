package com.doggy.clip_manager.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.feature.editor.engine.EditPlanner
import com.doggy.clip_manager.feature.editor.engine.FlipRange
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.SpeedRange
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class EditorEffectsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun exportSpec_everyOfferedSpeedStepPassesTheEngineEffectCheck() {
        val durationUs = 1_000 * SEC
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", durationUs)
        SPEED_STEPS.forEachIndexed { i, step ->
            viewModel.setSelection(i * 10 * SEC, i * 10 * SEC + 5 * SEC)
            viewModel.addSpeed(step)
        }

        val effects = requireNotNull(viewModel.exportSpec()).effects

        assertEquals(SPEED_STEPS, effects.speeds.map { it.speed })
        EditPlanner.validateEffects(effects, durationUs)
    }

    @Test
    fun addSpeed_everySpeedStepIsAccepted() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 1_000 * SEC)

        SPEED_STEPS.forEachIndexed { i, step ->
            viewModel.setSelection(i * 10 * SEC, i * 10 * SEC + 5 * SEC)

            assertTrue("speed=$step should be accepted", viewModel.addSpeed(step))
        }

        assertEquals(SPEED_STEPS, viewModel.speeds.map { it.speed })
    }

    @Test
    fun addSpeed_aSpeedOutsideTheAllowedStepsIsRejected() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)

        val accepted = viewModel.addSpeed(3f)

        assertFalse(accepted)
        assertTrue(viewModel.speeds.isEmpty())
    }

    @Test
    fun updateSpeed_aSpeedOutsideTheAllowedStepsIsRejected() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)
        viewModel.addSpeed(2f)
        val before = viewModel.speeds

        val accepted = viewModel.updateSpeed(0, SpeedRange(TimeRange(0L, 4 * SEC), 3f))

        assertFalse(accepted)
        assertEquals(before, viewModel.speeds)
    }

    @Test
    fun addSpeedAndUpdateSpeed_anOverlappingRangeIsRejectedByBothAddAndUpdate() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)
        viewModel.addSpeed(2f)
        viewModel.setSelection(6 * SEC, 8 * SEC)
        viewModel.addSpeed(1.25f)
        val before = viewModel.speeds

        viewModel.setSelection(3 * SEC, 5 * SEC)
        val addRejected = viewModel.addSpeed(1.5f)
        val updateRejected = viewModel.updateSpeed(1, SpeedRange(TimeRange(3 * SEC, 5 * SEC), 1.5f))

        assertFalse("overlapping add should be rejected", addRejected)
        assertFalse("overlapping update should be rejected", updateRejected)
        assertEquals(before, viewModel.speeds)
    }

    @Test
    fun addSpeed_touchingRangesAreAllowedNotOverlapping() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)
        viewModel.addSpeed(2f)

        viewModel.setSelection(4 * SEC, 6 * SEC)
        val accepted = viewModel.addSpeed(1.5f)

        assertTrue(accepted)
        assertEquals(
            listOf(SpeedRange(TimeRange(0L, 4 * SEC), 2f), SpeedRange(TimeRange(4 * SEC, 6 * SEC), 1.5f)),
            viewModel.speeds,
        )
    }

    @Test
    fun addFlip_bothAxesFalseIsRejected() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)

        val accepted = viewModel.addFlip(horizontal = false, vertical = false)

        assertFalse(accepted)
        assertTrue(viewModel.flips.isEmpty())
    }

    @Test
    fun updateFlip_bothAxesFalseIsRejectedAndLeavesTheEntryUnchanged() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)
        viewModel.addFlip(horizontal = true, vertical = false)
        val before = viewModel.flips

        val accepted = viewModel.updateFlip(0, FlipRange(TimeRange(0L, 4 * SEC), horizontal = false, vertical = false))

        assertFalse(accepted)
        assertEquals(before, viewModel.flips)
    }

    @Test
    fun updateSpeed_anOutOfBoundsRangeIsStoredClamped() {
        val duration = 10 * SEC
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", duration)
        viewModel.setSelection(1 * SEC, 2 * SEC)
        viewModel.addSpeed(1.25f)

        val accepted = viewModel.updateSpeed(0, SpeedRange(TimeRange(-1 * SEC, duration + 1 * SEC), 1.5f))

        assertTrue(accepted)
        val expectedRange = clampSelection(duration, -1 * SEC, duration + 1 * SEC)
        assertEquals(expectedRange, viewModel.speeds[0].range)
        assertEquals(1.5f, viewModel.speeds[0].speed)
    }

    @Test
    fun updateFlip_anOutOfBoundsRangeIsStoredClamped() {
        val duration = 10 * SEC
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", duration)
        viewModel.setSelection(1 * SEC, 2 * SEC)
        viewModel.addFlip(horizontal = true, vertical = false)

        val accepted = viewModel.updateFlip(
            0,
            FlipRange(TimeRange(-1 * SEC, duration + 1 * SEC), horizontal = true, vertical = true),
        )

        assertTrue(accepted)
        val expectedRange = clampSelection(duration, -1 * SEC, duration + 1 * SEC)
        assertEquals(expectedRange, viewModel.flips[0].range)
        assertTrue(viewModel.flips[0].horizontal)
        assertTrue(viewModel.flips[0].vertical)
    }

    @Test
    fun begin_openingADifferentFileResetsEffectsToDefaults() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/a.mp4", 10 * SEC)
        viewModel.chooseRatio(RatioPreset.WIDE)
        viewModel.chooseFrameMode(FrameMode.FIT)
        viewModel.setSelection(0L, 2 * SEC)
        viewModel.addSpeed(2f)
        viewModel.addFlip(horizontal = true, vertical = false)

        viewModel.begin("/b.mp4", 10 * SEC)

        assertEquals(RatioPreset.ORIGINAL, viewModel.ratioPreset)
        assertEquals(FrameMode.CROP, viewModel.frameMode)
        assertTrue(viewModel.flips.isEmpty())
        assertTrue(viewModel.speeds.isEmpty())
    }

    @Test
    fun begin_reopeningAfterEndKeepsTheEffects() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/a.mp4", 10 * SEC)
        viewModel.chooseRatio(RatioPreset.WIDE)
        viewModel.chooseFrameMode(FrameMode.FIT)
        viewModel.setSelection(0L, 2 * SEC)
        viewModel.addSpeed(2f)
        viewModel.addFlip(horizontal = true, vertical = false)
        val speedsBefore = viewModel.speeds
        val flipsBefore = viewModel.flips

        viewModel.end()
        viewModel.begin("/a.mp4", 10 * SEC)

        assertEquals(RatioPreset.WIDE, viewModel.ratioPreset)
        assertEquals(FrameMode.FIT, viewModel.frameMode)
        assertEquals(speedsBefore, viewModel.speeds)
        assertEquals(flipsBefore, viewModel.flips)
    }

    @Test
    fun begin_reopeningTheOriginalFileAfterASecondFileResetsEffects() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/a.mp4", 10 * SEC)
        viewModel.chooseRatio(RatioPreset.WIDE)
        viewModel.chooseFrameMode(FrameMode.FIT)
        viewModel.setSelection(0L, 2 * SEC)
        viewModel.addSpeed(2f)
        viewModel.addFlip(horizontal = true, vertical = false)

        viewModel.begin("/b.mp4", 10 * SEC)
        viewModel.begin("/a.mp4", 10 * SEC)

        assertEquals(RatioPreset.ORIGINAL, viewModel.ratioPreset)
        assertEquals(FrameMode.CROP, viewModel.frameMode)
        assertTrue(viewModel.flips.isEmpty())
        assertTrue(viewModel.speeds.isEmpty())
    }

    @Test
    fun removeSpeed_outOfRangeIndexDoesNotThrowAndLeavesTheListUnchanged() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)
        viewModel.addSpeed(2f)
        val before = viewModel.speeds

        viewModel.removeSpeed(5)

        assertEquals(before, viewModel.speeds)
    }

    @Test
    fun removeFlip_outOfRangeIndexDoesNotThrowAndLeavesTheListUnchanged() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)
        viewModel.addFlip(horizontal = true, vertical = false)
        val before = viewModel.flips

        viewModel.removeFlip(5)

        assertEquals(before, viewModel.flips)
    }

    @Test
    fun updateSpeed_outOfRangeIndexReturnsFalseWithoutThrowing() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)

        val accepted = viewModel.updateSpeed(0, SpeedRange(TimeRange(0L, 4 * SEC), 1.5f))

        assertFalse(accepted)
        assertTrue(viewModel.speeds.isEmpty())
    }

    @Test
    fun updateFlip_outOfRangeIndexReturnsFalseWithoutThrowing() {
        val viewModel = EditorViewModel(SavedStateHandle())
        viewModel.begin("/in.mp4", 10 * SEC)
        viewModel.setSelection(0L, 4 * SEC)

        val accepted = viewModel.updateFlip(0, FlipRange(TimeRange(0L, 4 * SEC), horizontal = true, vertical = false))

        assertFalse(accepted)
        assertTrue(viewModel.flips.isEmpty())
    }
}
