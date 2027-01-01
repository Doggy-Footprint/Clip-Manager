package com.doggy.clip_manager.feature.editor

import com.doggy.clip_manager.feature.editor.engine.ConcatStrategy
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.EditEffects
import com.doggy.clip_manager.feature.editor.engine.EditSpec
import com.doggy.clip_manager.feature.editor.engine.EditState
import com.doggy.clip_manager.feature.editor.engine.FlipRange
import com.doggy.clip_manager.feature.editor.engine.FrameLayout
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.ImageOverlay
import com.doggy.clip_manager.feature.editor.engine.NormalizedPoint
import com.doggy.clip_manager.feature.editor.engine.OverlaySpec
import com.doggy.clip_manager.feature.editor.engine.QuarterTurn
import com.doggy.clip_manager.feature.editor.engine.SpeedRange
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.feature.editor.engine.isBlankText

internal const val MIN_SELECTION_US = 100_000L

internal val SPEED_STEPS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

internal enum class RatioPreset(val width: Int, val height: Int) {
    ORIGINAL(0, 0),
    SQUARE(1, 1),
    WIDE(16, 9),
    TALL(9, 16),
    CLASSIC(4, 3),
}

internal fun frameLayoutOf(preset: RatioPreset, mode: FrameMode): FrameLayout =
    if (preset == RatioPreset.ORIGINAL) {
        FrameLayout.Original
    } else {
        FrameLayout.Ratio(preset.width, preset.height, mode, NormalizedPoint(0.5f, 0.5f))
    }

internal fun speedsOverlap(speeds: List<SpeedRange>): Boolean =
    speeds.sortedBy { it.range.startUs }.zipWithNext().any { (left, right) -> right.range.startUs < left.range.endUs }

internal fun defaultSelection(durationUs: Long): TimeRange =
    TimeRange(0L, maxOf(durationUs, 0L))

internal fun clampSelection(durationUs: Long, startUs: Long, endUs: Long): TimeRange {
    val duration = maxOf(durationUs, 0L)
    if (duration < MIN_SELECTION_US) return TimeRange(0L, duration)
    val start = startUs.coerceIn(0L, duration - MIN_SELECTION_US)
    val end = endUs.coerceIn(start + MIN_SELECTION_US, duration)
    return TimeRange(start, end)
}

internal fun fitsDuration(durationUs: Long, range: TimeRange): Boolean =
    clampSelection(durationUs, range.startUs, range.endUs) == range

internal fun withRange(overlay: OverlaySpec, id: String, range: TimeRange): OverlaySpec = when (overlay) {
    is TextOverlay -> overlay.copy(id = id, range = range)
    is ImageOverlay -> overlay.copy(id = id, range = range)
}

private fun speedPiecesOf(keep: TimeRange, speeds: List<SpeedRange>): List<Pair<TimeRange, Float>> {
    val overlapping = speeds.mapNotNull { speed ->
        val start = maxOf(speed.range.startUs, keep.startUs)
        val end = minOf(speed.range.endUs, keep.endUs)
        if (end > start) TimeRange(start, end) to speed.speed else null
    }.sortedBy { it.first.startUs }
    val pieces = mutableListOf<Pair<TimeRange, Float>>()
    var cursor = keep.startUs
    for ((range, speed) in overlapping) {
        if (range.startUs > cursor) pieces += TimeRange(cursor, range.startUs) to 1f
        pieces += range to speed
        cursor = maxOf(cursor, range.endUs)
    }
    if (cursor < keep.endUs) pieces += TimeRange(cursor, keep.endUs) to 1f
    return pieces
}

private fun localOffsetUs(pieces: List<Pair<TimeRange, Float>>, t: Long): Long {
    var offset = 0L
    for ((range, speed) in pieces) {
        when {
            range.endUs <= t -> offset += ((range.endUs - range.startUs) / speed).toLong()
            range.startUs < t -> {
                offset += ((t - range.startUs) / speed).toLong()
                return offset
            }
            else -> return offset
        }
    }
    return offset
}

internal fun toOutputOverlays(
    keepRanges: List<TimeRange>,
    speeds: List<SpeedRange>,
    overlays: List<OverlaySpec>,
): List<OverlaySpec> {
    val piecesByKeep = keepRanges.filter { it.endUs > it.startUs }
        .sortedBy { it.startUs }
        .map { keep -> keep to speedPiecesOf(keep, speeds) }
    return overlays.flatMap { overlay ->
        var consumedUs = 0L
        var spanIndex = 0
        buildList {
            for ((keep, pieces) in piecesByKeep) {
                val start = maxOf(overlay.range.startUs, keep.startUs)
                val end = minOf(overlay.range.endUs, keep.endUs)
                if (end > start) {
                    val mapped = TimeRange(
                        consumedUs + localOffsetUs(pieces, start),
                        consumedUs + localOffsetUs(pieces, end),
                    )
                    val id = if (spanIndex == 0) overlay.id else "${overlay.id}#$spanIndex"
                    add(withRange(overlay, id, mapped))
                    spanIndex++
                }
                consumedUs += pieces.sumOf { (range, speed) -> ((range.endUs - range.startUs) / speed).toLong() }
            }
        }
    }
}

internal fun editorExportSpec(
    inputPath: String,
    selection: TimeRange,
    cutMode: CutMode,
    overlays: List<OverlaySpec>,
    frameLayout: FrameLayout,
    flips: List<FlipRange>,
    speeds: List<SpeedRange>,
    removeAudio: Boolean = false,
    turn: QuarterTurn = QuarterTurn.NONE,
): EditSpec {
    val keepRanges = listOf(selection)
    return EditSpec(
        inputPath = inputPath,
        keepRanges = keepRanges,
        cutMode = cutMode,
        effects = EditEffects(
            frameLayout = frameLayout,
            flips = flips,
            speeds = speeds,
            overlays = toOutputOverlays(keepRanges, speeds, overlays.filterNot { it.isBlankText }),
        ),
        concatStrategy = ConcatStrategy.SEGMENT_CONCAT,
        removeAudio = removeAudio,
        turn = turn,
    )
}

internal fun isExporting(state: EditState): Boolean = state is EditState.Running
