package com.doggy.clip_manager.feature.editor

import android.media.MediaFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.doggy.clip_manager.feature.editor.engine.CopyBlock
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.ProbedStreamCopyCheck
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict
import com.doggy.clip_manager.feature.editor.engine.StreamCopy
import com.doggy.clip_manager.feature.editor.engine.StreamCopyCheck
import com.doggy.clip_manager.feature.editor.engine.UnreadableSource

internal val LocalStreamCopyCheck = staticCompositionLocalOf<StreamCopyCheck> { ProbedStreamCopyCheck }

internal sealed interface CutOutcome {
    data object Reencoded : CutOutcome
    data object ReencodedForEffects : CutOutcome
    data object Checking : CutOutcome
    data class Copied(val extension: String) : CutOutcome
    data class Blocked(val block: CopyBlock) : CutOutcome
    data object Unreadable : CutOutcome

    val refused: Boolean
        get() = this is Blocked || this is Unreadable
}

internal fun cutOutcome(requested: CutMode, effective: CutMode, verdict: SourceVerdict?): CutOutcome = when {
    verdict == UnreadableSource -> CutOutcome.Unreadable
    requested == CutMode.PRECISE -> CutOutcome.Reencoded
    effective == CutMode.PRECISE -> CutOutcome.ReencodedForEffects
    verdict is StreamCopy.Possible -> CutOutcome.Copied(verdict.container.extension)
    verdict is StreamCopy.Blocked -> CutOutcome.Blocked(verdict.block)
    else -> CutOutcome.Checking
}

@Composable
internal fun CutModeSection(
    selected: CutMode,
    outcome: CutOutcome,
    contentColor: Color,
    spacing: Dp,
    onSelect: (CutMode) -> Unit,
    onAddText: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
        CutMode.entries.forEach { mode ->
            FilterChip(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                label = {
                    Text(
                        stringResource(
                            if (mode == CutMode.FAST) R.string.feature_editor_cut_lossless
                            else R.string.feature_editor_cut_precise,
                        ),
                    )
                },
            )
        }
        AssistChip(onClick = onAddText, label = { Text(stringResource(R.string.feature_editor_add_text)) })
    }
    outcomeNote(outcome)?.let { note ->
        Text(
            note,
            color = if (outcome.refused) MaterialTheme.colorScheme.error else contentColor,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun outcomeNote(outcome: CutOutcome): String? = when (outcome) {
    CutOutcome.Reencoded, CutOutcome.Checking -> null
    CutOutcome.ReencodedForEffects -> stringResource(R.string.feature_editor_lossless_effects)
    is CutOutcome.Copied -> stringResource(R.string.feature_editor_lossless_ready, outcome.extension)
    is CutOutcome.Blocked -> losslessBlockedText(outcome.block)
    CutOutcome.Unreadable -> stringResource(R.string.feature_editor_unreadable)
}

@Composable
internal fun losslessBlockedText(block: CopyBlock): String =
    stringResource(
        R.string.feature_editor_lossless_blocked,
        when (block) {
            is CopyBlock.Video -> stringResource(R.string.feature_editor_lossless_block_video, codecName(block.mime))
            is CopyBlock.Audio -> stringResource(R.string.feature_editor_lossless_block_audio, codecName(block.mime))
            CopyBlock.SeveralAudioTracks -> stringResource(R.string.feature_editor_lossless_block_audio_tracks)
            CopyBlock.ReorderedFrames -> stringResource(R.string.feature_editor_lossless_block_reordered)
        },
    )

private val CODEC_NAMES = mapOf(
    MediaFormat.MIMETYPE_VIDEO_AVC to "H.264",
    MediaFormat.MIMETYPE_VIDEO_HEVC to "H.265",
    MediaFormat.MIMETYPE_VIDEO_VP8 to "VP8",
    MediaFormat.MIMETYPE_VIDEO_VP9 to "VP9",
    MediaFormat.MIMETYPE_VIDEO_AV1 to "AV1",
    MediaFormat.MIMETYPE_VIDEO_MPEG2 to "MPEG-2",
    MediaFormat.MIMETYPE_VIDEO_MPEG4 to "MPEG-4",
    MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION to "Dolby Vision",
    MediaFormat.MIMETYPE_AUDIO_AAC to "AAC",
    MediaFormat.MIMETYPE_AUDIO_MPEG to "MP3",
    MediaFormat.MIMETYPE_AUDIO_AC3 to "AC-3",
    MediaFormat.MIMETYPE_AUDIO_EAC3 to "E-AC-3",
    MediaFormat.MIMETYPE_AUDIO_RAW to "PCM",
    MediaFormat.MIMETYPE_AUDIO_OPUS to "Opus",
    MediaFormat.MIMETYPE_AUDIO_VORBIS to "Vorbis",
)

private fun codecName(mime: String): String = CODEC_NAMES[mime] ?: mime.substringAfter('/').uppercase()
