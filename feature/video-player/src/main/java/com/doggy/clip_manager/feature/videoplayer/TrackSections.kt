package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack
import java.util.Locale
import kotlin.math.abs

private const val SUBTITLE_SYNC_STEP_MS = 100L

@Composable
internal fun AudioTrackSection(choices: TrackChoices, onSelect: (streamIndex: Int) -> Unit) {
    if (choices.audio.isEmpty()) return
    SectionTitle(R.string.feature_video_player_audio_title)
    Column(Modifier.selectableGroup()) {
        choices.audio.forEachIndexed { i, track ->
            TrackRow(track, i + 1, selected = track.streamIndex == choices.selectedAudio) { onSelect(track.streamIndex) }
        }
    }
}

@Composable
internal fun SubtitleSection(
    choices: TrackChoices,
    onSelect: (SubtitleChoice) -> Unit,
    onOffsetChange: (offsetMs: Long) -> Unit,
    onOpenFile: () -> Unit,
) {
    val nothingToShow = choices.externalSubtitles.isEmpty() && choices.subtitles.isEmpty()
    SectionTitle(R.string.feature_video_player_subtitles_title)
    Column(Modifier.selectableGroup()) {
        ChoiceRow(
            title = stringResource(R.string.feature_video_player_subtitles_off),
            summary = if (nothingToShow) stringResource(R.string.feature_video_player_subtitles_none) else null,
            selected = choices.subtitle == SubtitleChoice.Off,
        ) { onSelect(SubtitleChoice.Off) }
        choices.externalSubtitles.forEach { subtitles ->
            val choice = SubtitleChoice.External(subtitles.key)
            ChoiceRow(
                title = subtitles.label,
                summary = stringResource(R.string.feature_video_player_subtitles_external),
                selected = choices.subtitle == choice,
            ) { onSelect(choice) }
        }
        choices.subtitles.forEachIndexed { i, track ->
            val choice = SubtitleChoice.Embedded(track.streamIndex)
            TrackRow(track, i + 1, selected = choices.subtitle == choice) { onSelect(choice) }
        }
    }
    OpenSubtitleFileRow(onOpenFile)
    if (choices.subtitle != SubtitleChoice.Off) SubtitleSyncRow(choices.subtitleOffsetMs, onOffsetChange)
}

@Composable
private fun OpenSubtitleFileRow(onClick: () -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    val label = stringResource(R.string.feature_video_player_subtitle_file_open)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = padding, vertical = padding / 4),
    ) {
        Icon(ClipIcons.FolderOpen, contentDescription = null)
        Spacer(Modifier.width(padding))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SubtitleSyncRow(offsetMs: Long, onOffsetChange: (offsetMs: Long) -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    val step = seconds(SUBTITLE_SYNC_STEP_MS)
    val earlier = stringResource(R.string.feature_video_player_subtitle_sync_earlier_action, step)
    val later = stringResource(R.string.feature_video_player_subtitle_sync_later_action, step)
    val reset = stringResource(R.string.feature_video_player_subtitle_sync_reset_action)
    Text(
        text = stringResource(R.string.feature_video_player_subtitle_sync_title),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(start = padding, end = padding, top = padding / 2),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(padding / 2),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = padding),
    ) {
        OutlinedButton(
            onClick = { onOffsetChange(offsetMs - SUBTITLE_SYNC_STEP_MS) },
            modifier = Modifier.semantics { contentDescription = earlier },
        ) { Text(subtitleOffsetLabel(-SUBTITLE_SYNC_STEP_MS)) }
        Text(
            text = subtitleOffsetLabel(offsetMs),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = dimensionResource(R.dimen.feature_video_player_subtitle_sync_value_width))
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = { onOffsetChange(offsetMs + SUBTITLE_SYNC_STEP_MS) },
            modifier = Modifier.semantics { contentDescription = later },
        ) { Text(subtitleOffsetLabel(SUBTITLE_SYNC_STEP_MS)) }
        if (offsetMs != 0L) {
            TextButton(onClick = { onOffsetChange(0L) }, modifier = Modifier.semantics { contentDescription = reset }) {
                Text(stringResource(R.string.feature_video_player_subtitle_sync_reset))
            }
        }
    }
}

@Composable
private fun subtitleOffsetLabel(offsetMs: Long): String {
    val amount = seconds(abs(offsetMs))
    return when {
        offsetMs > 0 -> stringResource(R.string.feature_video_player_subtitle_sync_later, amount)
        offsetMs < 0 -> stringResource(R.string.feature_video_player_subtitle_sync_earlier, amount)
        else -> stringResource(R.string.feature_video_player_subtitle_sync_matched)
    }
}

private fun seconds(ms: Long): String = String.format(Locale.ROOT, "%.1f", ms / 1_000.0)

@Composable
private fun TrackRow(track: MediaTrack, number: Int, selected: Boolean, onClick: () -> Unit) {
    ChoiceRow(
        title = trackLabel(track, number),
        summary = if (track.playable) null else stringResource(R.string.feature_video_player_track_unsupported),
        selected = selected,
        enabled = track.playable,
        onClick = onClick,
    )
}
