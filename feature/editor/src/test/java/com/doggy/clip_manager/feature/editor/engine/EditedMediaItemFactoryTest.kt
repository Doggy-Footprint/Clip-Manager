package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItem
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEC = 1_000_000L
private const val WIDTH = 320
private const val HEIGHT = 180

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditedMediaItemFactoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun removingTheSound_silencesEveryPieceOfThePreviewAndTheExport() {
        val spec = EditSpec(
            inputPath = "/in.mp4",
            keepRanges = listOf(TimeRange(0L, 2 * SEC), TimeRange(4 * SEC, 6 * SEC)),
            cutMode = CutMode.PRECISE,
            effects = EditEffects(speeds = listOf(SpeedRange(TimeRange(SEC, 2 * SEC), 2f))),
        )

        assertEquals(listOf(false, false), preview(spec).map { it.removeAudio })
        assertEquals(listOf(false, false, false), export(spec).map { it.removeAudio })
        assertEquals(listOf(true, true), preview(spec.copy(removeAudio = true)).map { it.removeAudio })
        assertEquals(listOf(true, true, true), export(spec.copy(removeAudio = true)).map { it.removeAudio })
    }

    private fun preview(spec: EditSpec): List<EditedMediaItem> =
        EditedMediaItemFactory.buildPreview(context, spec, 10 * SEC, WIDTH, HEIGHT)

    private fun export(spec: EditSpec): List<EditedMediaItem> =
        EditedMediaItemFactory.buildItems(
            context = context,
            spec = spec,
            segments = EditPlanner.plan(10 * SEC, spec.keepRanges, spec.effects).segments,
            sourceWidth = WIDTH,
            sourceHeight = HEIGHT,
            overlays = spec.effects.overlays,
            outputOffsetStartUs = 0L,
        )
}
