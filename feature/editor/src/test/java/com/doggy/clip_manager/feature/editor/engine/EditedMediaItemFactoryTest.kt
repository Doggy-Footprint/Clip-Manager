package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import androidx.media3.transformer.EditedMediaItem
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEC = 1_000_000L
private const val WIDTH = 320
private const val HEIGHT = 180
private const val PROBE_PX = 20

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditedMediaItemFactoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val wholeClip = EditSpec("/in.mp4", listOf(TimeRange(0L, 2 * SEC)), CutMode.PRECISE)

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

    @Test
    fun aTurn_movesTheTopLeftCornerClockwiseInThePreviewAndTheExport() {
        val topLeft = Corner(-1, 1)
        val expected = listOf(
            topLeft to Size(WIDTH, HEIGHT),
            Corner(1, 1) to Size(HEIGHT, WIDTH),
            Corner(1, -1) to Size(WIDTH, HEIGHT),
            Corner(-1, -1) to Size(HEIGHT, WIDTH),
        )

        val turned = QuarterTurn.entries.map { wholeClip.copy(turn = it) }

        assertEquals(expected, turned.map { preview(it).single().shown(topLeft) })
        assertEquals(expected, turned.map { export(it).single().shown(topLeft) })
    }

    @Test
    fun aRatioOnATurnedClip_fillsThatRatioWithoutStretchingThePicture() {
        val crop = wholeClip.copy(
            turn = QuarterTurn.RIGHT,
            effects = EditEffects(frameLayout = FrameLayout.Ratio(16, 9, FrameMode.CROP)),
        )

        listOf(preview(crop).single(), export(crop).single()).forEach { item ->
            val (center, size) = item.shown(floatArrayOf(0f, 0f))
            val (right, _) = item.shown(floatArrayOf(2f * PROBE_PX / WIDTH, 0f))
            val (down, _) = item.shown(floatArrayOf(0f, 2f * PROBE_PX / HEIGHT))
            val sidewaysPx = abs(right[1] - center[1]) * size.height / 2f
            val uprightPx = abs(down[0] - center[0]) * size.width / 2f

            assertEquals(16f / 9f, size.width.toFloat() / size.height, 0.01f)
            assertEquals(1f, sidewaysPx / uprightPx, 0.03f)
        }
    }

    @Test
    fun aMirrorOnATurnedClip_mirrorsThePictureAsItIsShown() {
        val mirrored = wholeClip.copy(
            turn = QuarterTurn.RIGHT,
            effects = EditEffects(flips = listOf(FlipRange(TimeRange(0L, 2 * SEC), horizontal = true, vertical = false))),
        )

        assertEquals(Corner(-1, 1) to Size(HEIGHT, WIDTH), preview(mirrored).single().shown(Corner(-1, 1)))
        assertEquals(Corner(-1, 1) to Size(HEIGHT, WIDTH), export(mirrored).single().shown(Corner(-1, 1)))
    }

    private data class Corner(val x: Int, val y: Int)

    private fun EditedMediaItem.shown(corner: Corner): Pair<Corner, Size> {
        val (point, size) = shown(floatArrayOf(corner.x.toFloat(), corner.y.toFloat()))
        return Corner(point[0].roundToInt(), point[1].roundToInt()) to size
    }

    private fun EditedMediaItem.shown(point: FloatArray): Pair<FloatArray, Size> {
        var size = Size(WIDTH, HEIGHT)
        effects.videoEffects.filterIsInstance<MatrixTransformation>().forEach { effect ->
            size = effect.configure(size.width, size.height)
            effect.getMatrix(0L).mapPoints(point)
        }
        return point to size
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
