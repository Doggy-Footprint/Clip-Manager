package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import java.math.BigDecimal

private const val DISABLED_ALPHA = 0.38f

internal data class TrackTools(
    val canKeepInfo: Boolean = false,
    val hasCover: Boolean = false,
    val changingCover: Boolean = false,
    val floating: Boolean? = null,
    val canEditInfo: Boolean = false,
    val subtitles: List<Subtitle> = emptyList(),
    val subtitle: Subtitle? = null,
    val sleep: SleepTools? = null,
)

internal data class TrackToolActions(
    val onAddBookmark: () -> Unit = {},
    val onOpenBookmarks: () -> Unit = {},
    val onOpenQueue: () -> Unit = {},
    val onChooseCover: () -> Unit = {},
    val onClearCover: () -> Unit = {},
    val onToggleFloating: () -> Unit = {},
    val onEditInfo: () -> Unit = {},
    val onChooseSubtitle: (Subtitle) -> Unit = {},
    val sleep: SleepActions = SleepActions(),
)

@Composable
internal fun TrackToolRow(speed: Float, onSetSpeed: (Float) -> Unit, tools: TrackTools, actions: TrackToolActions) {
    FlowRow(horizontalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
        SpeedButton(speed, onSetSpeed)
        IconButton(onClick = actions.onOpenQueue) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = stringResource(R.string.feature_audio_player_queue))
        }
        BookmarkButton(tools.canKeepInfo, actions.onAddBookmark, actions.onOpenBookmarks)
        if (tools.subtitles.size > 1) SubtitleButton(tools.subtitles, tools.subtitle, actions.onChooseSubtitle)
        CoverButton(tools, actions)
        if (tools.floating != null) {
            StateToggle(tools.floating, actions.onToggleFloating) {
                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = stringResource(R.string.feature_audio_player_floating))
            }
        }
        if (tools.canEditInfo) {
            IconButton(onClick = actions.onEditInfo) {
                Icon(ClipIcons.Edit, contentDescription = stringResource(R.string.feature_audio_player_edit_info))
            }
        }
        if (tools.sleep != null) SleepButton(tools.sleep, actions.sleep)
    }
}

internal fun speedLabel(speed: Float): String = BigDecimal(speed.toString()).stripTrailingZeros().toPlainString()

@Composable
private fun SpeedButton(speed: Float, onSelect: (Float) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val description = stringResource(R.string.feature_audio_player_speed)
    Box {
        TextButton(onClick = { expanded = true }, modifier = Modifier.semantics { contentDescription = description }) {
            Text(stringResource(R.string.feature_audio_player_speed_value, speedLabel(speed)))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PLAYBACK_SPEEDS.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.feature_audio_player_speed_value, speedLabel(option))) },
                    leadingIcon = { if (option == speed) Icon(Icons.Rounded.Check, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun SubtitleButton(subtitles: List<Subtitle>, chosen: Subtitle?, onChoose: (Subtitle) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.Subtitles, contentDescription = stringResource(R.string.feature_audio_player_subtitle))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            subtitles.forEach { subtitle ->
                DropdownMenuItem(
                    text = { SubtitleName(subtitle) },
                    leadingIcon = {
                        if (subtitle == chosen) Icon(Icons.Rounded.Check, stringResource(R.string.feature_audio_player_subtitle_chosen))
                    },
                    onClick = {
                        expanded = false
                        onChoose(subtitle)
                    },
                )
            }
        }
    }
}

@Composable
private fun SubtitleName(subtitle: Subtitle) {
    Column {
        subtitle.language?.let { Text(languageLabel(it)) }
        Text(
            subtitle.path.fileName,
            style = if (subtitle.language == null) LocalTextStyle.current else MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

@Composable
private fun BookmarkButton(enabled: Boolean, onAdd: () -> Unit, onOpenList: () -> Unit) {
    val description = stringResource(R.string.feature_audio_player_bookmark_add)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onLongClickLabel = stringResource(R.string.feature_audio_player_bookmark_open_list),
                onClick = onAdd,
                onLongClick = onOpenList,
            ),
    ) {
        Icon(
            ClipIcons.Bookmark,
            contentDescription = description,
            tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else DISABLED_ALPHA),
        )
    }
}

@Composable
private fun CoverButton(tools: TrackTools, actions: TrackToolActions) {
    var expanded by remember { mutableStateOf(false) }
    val items = listOf(
        R.string.feature_audio_player_cover_choose to actions.onChooseCover,
        R.string.feature_audio_player_cover_clear to actions.onClearCover,
    )
    Box {
        IconButton(
            onClick = { if (tools.hasCover) expanded = true else actions.onChooseCover() },
            enabled = tools.canKeepInfo && !tools.changingCover,
        ) {
            Icon(ClipIcons.Image, contentDescription = stringResource(R.string.feature_audio_player_cover))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        expanded = false
                        action()
                    },
                )
            }
        }
    }
}
