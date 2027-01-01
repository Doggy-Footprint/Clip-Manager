package com.doggy.clip_manager.feature.videoplayer.cover

import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.feature.videoplayer.engine.GifClip
import java.io.File

private const val COVER_GIF_MAX_SIDE = 320
internal const val COVER_FRAME_MAX_SIDE = 1_280
internal const val LONGEST_COVER_SECONDS = 10
internal const val SHORT_COVER_SECONDS = 3
internal const val LONG_COVER_SECONDS = 5

internal data class CoverMoment(
    val file: File,
    val fingerprint: String,
    val positionMs: Long,
    val durationMs: Long,
    val range: ClipRange?,
)

internal sealed interface CoverChoice {
    data object ShownFrame : CoverChoice

    data class SecondsFromHere(val seconds: Int) : CoverChoice

    data object RepeatedRange : CoverChoice
}

internal fun CoverMoment.clipFor(choice: CoverChoice): GifClip? = when (choice) {
    CoverChoice.ShownFrame -> null
    is CoverChoice.SecondsFromHere -> {
        val lengthMs = choice.seconds * 1_000L
        val startMs = positionMs.coerceAtMost(durationMs - lengthMs).coerceAtLeast(0L)
        GifClip(startMs, (startMs + lengthMs).coerceAtMost(durationMs), COVER_GIF_MAX_SIDE)
    }
    CoverChoice.RepeatedRange -> range?.let {
        val startMs = it.startUs / 1_000L
        GifClip(startMs, (it.endUs / 1_000L).coerceAtMost(startMs + LONGEST_COVER_SECONDS * 1_000L), COVER_GIF_MAX_SIDE)
    }
}
