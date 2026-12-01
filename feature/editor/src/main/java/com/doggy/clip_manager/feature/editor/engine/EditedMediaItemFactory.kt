package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import android.graphics.Matrix
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.SpeedParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import java.io.File

@UnstableApi
object EditedMediaItemFactory {

    fun build(
        context: Context,
        inputPath: String,
        durationUs: Long,
        keepRanges: List<TimeRange>,
        effects: EditEffects,
        sourceWidth: Int,
        sourceHeight: Int,
        outputOffsetStartUs: Long = 0L,
    ): List<EditedMediaItem> {
        val segments = EditPlanner.plan(durationUs, keepRanges, effects).segments
        return buildItems(
            context,
            inputPath,
            segments,
            effects.frameLayout,
            sourceWidth,
            sourceHeight,
            effects.overlays,
            outputOffsetStartUs,
            sourceDurationUs = durationUs,
        )
    }

    internal fun buildItems(
        context: Context,
        inputPath: String,
        segments: List<EditSegment>,
        frameLayout: FrameLayout,
        sourceWidth: Int,
        sourceHeight: Int,
        overlays: List<OverlaySpec>,
        outputOffsetStartUs: Long,
        sourceDurationUs: Long? = null,
    ): List<EditedMediaItem> {
        val overlayFactory = OverlayCompositionFactory(context)
        var outputOffsetUs = outputOffsetStartUs
        return segments.map { segment ->
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(File(inputPath)))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionUs(segment.range.startUs)
                        .setEndPositionUs(segment.range.endUs)
                        .build(),
                )
                .build()
            val segmentOutUs = ((segment.range.endUs - segment.range.startUs) / segment.speed).toLong()
            val segmentStartUs = outputOffsetUs
            val videoEffects = buildVideoEffects(frameLayout, sourceWidth, sourceHeight, segment) +
                overlayFactory.create(
                    overlays.mapNotNull { overlay ->
                        val start = maxOf(0L, overlay.range.startUs - segmentStartUs)
                        val end = minOf(segmentOutUs, overlay.range.endUs - segmentStartUs)
                        if (start < end) overlay.withRange(TimeRange(start, end)) else null
                    },
                )
            val builder = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
            if (sourceDurationUs != null) {
                builder.setDurationUs(sourceDurationUs)
            }
            if (segment.speed != 1f) {
                builder.setSpeed(
                    SpeedParameters(
                        object : SpeedProvider {
                            override fun getSpeed(timeUs: Long): Float = segment.speed

                            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
                        },
                        true,
                    ),
                )
            }
            outputOffsetUs += segmentOutUs
            builder.build()
        }
    }

    private fun buildVideoEffects(
        frameLayout: FrameLayout,
        sourceWidth: Int,
        sourceHeight: Int,
        segment: EditSegment,
    ): List<Effect> {
        val effects = buildFrameLayoutEffects(frameLayout, sourceWidth, sourceHeight).toMutableList()
        effects += ScaleAndRotateTransformation.Builder()
            .setScale(if (segment.horizontalFlip) -1f else 1f, if (segment.verticalFlip) -1f else 1f)
            .build()
        return effects
    }

    private fun buildFrameLayoutEffects(
        frameLayout: FrameLayout,
        sourceWidth: Int,
        sourceHeight: Int,
    ): List<Effect> {
        val effects = mutableListOf<Effect>()
        when (frameLayout) {
            FrameLayout.Original -> Unit
            is FrameLayout.Ratio -> {
                val output = EditPlanner.outputSize(sourceWidth, sourceHeight, frameLayout)
                when (frameLayout.mode) {
                    FrameMode.CROP -> {
                        val sourceAspect = sourceWidth.toFloat() / sourceHeight
                        val targetAspect = output.width.toFloat() / output.height
                        val cropWidth = minOf(1f, targetAspect / sourceAspect)
                        val cropHeight = minOf(1f, sourceAspect / targetAspect)
                        val centerX = frameLayout.cropCenter.x.coerceIn(cropWidth / 2f, 1f - cropWidth / 2f)
                        val centerY = frameLayout.cropCenter.y.coerceIn(cropHeight / 2f, 1f - cropHeight / 2f)
                        effects += Crop(
                            2f * (centerX - cropWidth / 2f) - 1f,
                            2f * (centerX + cropWidth / 2f) - 1f,
                            2f * (centerY - cropHeight / 2f) - 1f,
                            2f * (centerY + cropHeight / 2f) - 1f,
                        )
                        effects += Presentation.createForWidthAndHeight(
                            output.width, output.height, Presentation.LAYOUT_STRETCH_TO_FIT,
                        )
                    }
                    FrameMode.STRETCH -> effects += Presentation.createForWidthAndHeight(
                        output.width, output.height, Presentation.LAYOUT_STRETCH_TO_FIT,
                    )
                    FrameMode.FIT -> effects += Presentation.createForWidthAndHeight(
                        output.width, output.height, Presentation.LAYOUT_SCALE_TO_FIT,
                    )
                }
            }
        }
        return effects
    }

    fun buildPreview(
        context: Context,
        inputPath: String,
        durationUs: Long,
        keepRanges: List<TimeRange>,
        effects: EditEffects,
        sourceWidth: Int,
        sourceHeight: Int,
    ): List<EditedMediaItem> {
        EditPlanner.validateEffects(effects, durationUs)
        val kept = EditPlanner.normalizeKeepRanges(durationUs, keepRanges)
        val overlayFactory = OverlayCompositionFactory(context)
        return kept.map { keepRange ->
            buildPreviewItem(inputPath, durationUs, keepRange, effects, sourceWidth, sourceHeight, overlayFactory)
        }
    }

    private fun buildPreviewItem(
        inputPath: String,
        sourceDurationUs: Long,
        keepRange: TimeRange,
        effects: EditEffects,
        sourceWidth: Int,
        sourceHeight: Int,
        overlayFactory: OverlayCompositionFactory,
    ): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(File(inputPath)))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionUs(keepRange.startUs)
                    .setEndPositionUs(keepRange.endUs)
                    .build(),
            )
            .build()

        val speedSteps = EditPlanner.speedSegments(keepRange, effects.speeds)
        val hasSpeedChange = speedSteps.any { (_, speed) -> speed != 1f }

        val videoEffects = mutableListOf<Effect>()
        val audioProcessors = mutableListOf<AudioProcessor>()
        if (hasSpeedChange) {
            val speedProvider = KeepRangeSpeedProvider(keepRange, speedSteps)
            val speedChange = Effects.createExperimentalSpeedChangingEffect(speedProvider)
            audioProcessors += speedChange.first
            videoEffects += speedChange.second
        }
        videoEffects += buildFrameLayoutEffects(effects.frameLayout, sourceWidth, sourceHeight)
        videoEffects += TimeBasedFlip(keepRange, effects.flips, effects.speeds)
        videoEffects += overlayFactory.create(effects.overlays)

        return EditedMediaItem.Builder(mediaItem)
            .setDurationUs(sourceDurationUs)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()
    }
}

@UnstableApi
private class TimeBasedFlip(
    private val keepRange: TimeRange,
    private val flips: List<FlipRange>,
    private val speeds: List<SpeedRange>,
) : MatrixTransformation {
    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val sourceTimeUs = EditPlanner.sourceTimeForOutput(keepRange, speeds, presentationTimeUs)
        val (horizontal, vertical) = EditPlanner.flipAt(flips, sourceTimeUs)
        return Matrix().apply {
            setScale(if (horizontal) -1f else 1f, if (vertical) -1f else 1f)
        }
    }
}

@UnstableApi
private class KeepRangeSpeedProvider(
    keepRange: TimeRange,
    steps: List<Pair<TimeRange, Float>>,
) : SpeedProvider {
    private val clipRelativeSteps = steps.map { (range, speed) -> (range.startUs - keepRange.startUs) to speed }

    override fun getSpeed(timeUs: Long): Float =
        clipRelativeSteps.lastOrNull { (start, _) -> start <= timeUs }?.second ?: 1f

    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long =
        clipRelativeSteps.firstOrNull { (start, _) -> start > timeUs }?.first ?: C.TIME_UNSET
}
