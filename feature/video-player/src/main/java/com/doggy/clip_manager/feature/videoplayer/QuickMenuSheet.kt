package com.doggy.clip_manager.feature.videoplayer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.doggy.clip_manager.core.ui.SizeUnit
import com.doggy.clip_manager.core.ui.formatSize
import com.doggy.clip_manager.core.ui.formatTime
import java.io.File
import java.util.Locale
import com.doggy.clip_manager.core.ui.R as CoreUiR

internal data class VideoInfo(val path: String, val widthPx: Int, val heightPx: Int)

internal fun averageBitrateMbps(sizeBytes: Long?, durationMs: Long): Double? =
    if (sizeBytes == null || sizeBytes <= 0 || durationMs <= 0) null else sizeBytes * 8.0 / durationMs / 1_000.0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickMenuSheet(
    uiState: PlayerUiState,
    onRepeatModeChange: (RepeatMode) -> Unit,
    onSubtitlesEnabledChange: (Boolean) -> Unit,
    onAspectModeChange: (AspectMode) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = padding)) {
            SectionTitle(R.string.feature_video_player_speed_title)
            SpeedChoices(uiState.speed, onSpeedChange)
            SectionTitle(R.string.feature_video_player_repeat_title)
            Column(Modifier.selectableGroup()) {
                RepeatMode.entries.forEach { mode ->
                    val (title, summary) = repeatLabels(mode)
                    ChoiceRow(title, summary, selected = uiState.repeatMode == mode) { onRepeatModeChange(mode) }
                }
            }
            SectionTitle(R.string.feature_video_player_aspect_title)
            Column(Modifier.selectableGroup()) {
                AspectMode.entries.forEach { mode ->
                    val (title, summary) = aspectLabels(mode)
                    ChoiceRow(title, summary, selected = uiState.aspectMode == mode) { onAspectModeChange(mode) }
                }
            }
            SectionTitle(R.string.feature_video_player_subtitles_title)
            SubtitlesSwitch(uiState.subtitles, onSubtitlesEnabledChange)
            SectionTitle(R.string.feature_video_player_info_title)
            videoInfoRows(uiState).forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = padding, vertical = padding / 4)) {
                    Text(
                        text = stringResource(label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(2f))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = padding, end = padding, top = padding, bottom = padding / 2),
    )
}

private fun repeatLabels(mode: RepeatMode): Pair<Int, Int?> = when (mode) {
    RepeatMode.OFF -> R.string.feature_video_player_repeat_off to R.string.feature_video_player_repeat_off_summary
    RepeatMode.ONE -> R.string.feature_video_player_repeat_one to R.string.feature_video_player_repeat_one_summary
    RepeatMode.ALL -> R.string.feature_video_player_repeat_all to R.string.feature_video_player_repeat_all_summary
}

private fun aspectLabels(mode: AspectMode): Pair<Int, Int?> = when (mode) {
    AspectMode.FIT -> R.string.feature_video_player_aspect_fit to R.string.feature_video_player_aspect_fit_summary
    AspectMode.FILL -> R.string.feature_video_player_aspect_fill to R.string.feature_video_player_aspect_fill_summary
    AspectMode.STRETCH -> R.string.feature_video_player_aspect_stretch to R.string.feature_video_player_aspect_stretch_summary
    AspectMode.RATIO_16_9 -> R.string.feature_video_player_aspect_16_9 to null
    AspectMode.RATIO_4_3 -> R.string.feature_video_player_aspect_4_3 to null
}

@Composable
private fun ChoiceRow(@StringRes title: Int, @StringRes summary: Int?, selected: Boolean, onClick: () -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = padding, vertical = padding / 4),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(padding))
        Column {
            Text(text = stringResource(title), style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(
                    text = stringResource(summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SpeedChoices(current: Float, onSpeedChange: (Float) -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(padding / 2),
        modifier = Modifier.fillMaxWidth().padding(horizontal = padding).selectableGroup(),
    ) {
        PLAYBACK_SPEEDS.forEach { speed ->
            FilterChip(selected = speed == current, onClick = { onSpeedChange(speed) }, label = { Text(speedLabel(speed)) })
        }
    }
}

@Composable
private fun SubtitlesSwitch(subtitles: Subtitles, onEnabledChange: (Boolean) -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    val shown = subtitles == Subtitles.SHOWN
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = shown, enabled = subtitles != Subtitles.NONE, role = Role.Switch, onValueChange = onEnabledChange)
            .padding(horizontal = padding),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = stringResource(R.string.feature_video_player_subtitles_show), style = MaterialTheme.typography.bodyLarge)
            if (subtitles == Subtitles.NONE) {
                Text(
                    text = stringResource(R.string.feature_video_player_subtitles_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = shown, onCheckedChange = null, enabled = subtitles != Subtitles.NONE)
    }
}

@Composable
private fun videoInfoRows(uiState: PlayerUiState): List<Pair<Int, String>> {
    val info = uiState.info ?: return emptyList()
    val file = File(info.path)
    val size = uiState.sizeBytes?.let { formatSize(it) }
    val bitrate = averageBitrateMbps(uiState.sizeBytes, uiState.durationMs)
    return buildList {
        add(R.string.feature_video_player_info_name to file.name)
        file.parent?.let { add(R.string.feature_video_player_info_folder to it) }
        if (info.widthPx > 0 && info.heightPx > 0) {
            val resolution = stringResource(R.string.feature_video_player_info_resolution_value, info.widthPx, info.heightPx)
            add(R.string.feature_video_player_info_resolution to resolution)
        }
        if (uiState.durationMs > 0) add(R.string.feature_video_player_info_duration to formatTime(uiState.durationMs))
        if (size != null) {
            val unit = stringResource(
                if (size.unit == SizeUnit.GB) CoreUiR.string.core_ui_size_unit_gb else CoreUiR.string.core_ui_size_unit_mb,
            )
            add(R.string.feature_video_player_info_size to stringResource(CoreUiR.string.core_ui_size_badge, size.value, unit))
        }
        if (bitrate != null) {
            val mbps = String.format(Locale.ROOT, "%.1f", bitrate)
            add(R.string.feature_video_player_info_bitrate to stringResource(R.string.feature_video_player_info_bitrate_value, mbps))
        }
    }
}
