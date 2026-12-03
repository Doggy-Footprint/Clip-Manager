package com.doggy.clip_manager.feature.videoplayer

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.formatTime

private const val SKIP_STEP_MS = 5_000L
private const val CONTROL_BUTTON_COUNT = 7

@Composable
internal fun PlayerBottomBar(
    uiState: PlayerUiState,
    paneWidth: Dp,
    isFullscreen: Boolean,
    onSeekChange: (positionMs: Float) -> Unit,
    onSeekFinished: () -> Unit,
    onSkip: (deltaMs: Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val scrimColor = colorResource(R.color.feature_video_player_scrim)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, scrimColor)))
            .padding(
                horizontal = dimensionResource(R.dimen.feature_video_player_overlay_padding_horizontal),
                vertical = dimensionResource(R.dimen.feature_video_player_overlay_padding_vertical),
            ),
    ) {
        SeekRow(uiState, onSeekChange, onSeekFinished)
        ControlRow(
            uiState, paneWidth, isFullscreen, onSkip, onTogglePlayback, onSeekBack, onSeekForward, onPrevious, onNext,
            onToggleFullscreen,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekRow(
    uiState: PlayerUiState,
    onSeekChange: (positionMs: Float) -> Unit,
    onSeekFinished: () -> Unit,
) {
    val contentColor = colorResource(R.color.feature_video_player_content)
    val seekInactiveColor = colorResource(R.color.feature_video_player_seek_inactive)
    val markerColor = colorResource(R.color.feature_video_player_bookmark_marker)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = formatTime(uiState.positionMs),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor,
        )
        Spacer(Modifier.width(dimensionResource(R.dimen.feature_video_player_seek_time_spacing)))
        val valueMax = if (uiState.durationMs > 0) uiState.durationMs.toFloat() else 1f
        val thumbSize = dimensionResource(R.dimen.feature_video_player_seek_thumb_size)
        val trackHeight = dimensionResource(R.dimen.feature_video_player_seek_track_height)
        val markerWidth = dimensionResource(R.dimen.feature_video_player_bookmark_marker_width)
        val markerHeight = dimensionResource(R.dimen.feature_video_player_bookmark_marker_height)
        Slider(
            value = uiState.positionMs.toFloat(),
            valueRange = 0f..valueMax,
            enabled = uiState.opened,
            onValueChange = onSeekChange,
            onValueChangeFinished = onSeekFinished,
            thumb = { Spacer(Modifier.size(thumbSize)) },
            track = {
                val fraction = (uiState.positionMs / valueMax).coerceIn(0f, 1f)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(maxOf(trackHeight, markerHeight)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(trackHeight)) {
                        val centerY = size.height / 2
                        val filledX = size.width * fraction
                        drawLine(seekInactiveColor, Offset(0f, centerY), Offset(size.width, centerY), size.height)
                        drawLine(contentColor, Offset(0f, centerY), Offset(filledX, centerY), size.height)
                        drawCircle(contentColor, thumbSize.toPx() / 2, Offset(filledX, centerY))
                    }
                    uiState.bookmarks.forEach { bookmark ->
                        val markerFraction = (bookmark.position / valueMax).coerceIn(0f, 1f)
                        Box(
                            Modifier
                                .offset(x = maxWidth * markerFraction - markerWidth / 2)
                                .size(markerWidth, markerHeight)
                                .background(markerColor)
                                .testTag("bookmarkMarker"),
                        )
                    }
                }
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(dimensionResource(R.dimen.feature_video_player_seek_time_spacing)))
        Text(
            text = formatTime(uiState.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor,
        )
    }
}

@Composable
private fun ControlRow(
    uiState: PlayerUiState,
    paneWidth: Dp,
    isFullscreen: Boolean,
    onSkip: (deltaMs: Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val iconColors = playerIconColors()
    val controlSpacing = paneWidth * ResourcesCompat.getFloat(
        LocalContext.current.resources,
        R.dimen.feature_video_player_control_spacing_ratio,
    )
    val buttonSize = dimensionResource(R.dimen.feature_video_player_control_button_size)
    val iconSize = dimensionResource(R.dimen.feature_video_player_control_icon_size)
    val fullscreenSize = dimensionResource(R.dimen.feature_video_player_action_button_size)
    val rowWidth = paneWidth - dimensionResource(R.dimen.feature_video_player_overlay_padding_horizontal) * 2
    val fitsCentered = rowWidth >= buttonSize * CONTROL_BUTTON_COUNT +
        controlSpacing * (CONTROL_BUTTON_COUNT - 1) + fullscreenSize * 2
    val density = LocalDensity.current
    fun Dp.floorToPx(): Dp = with(density) { toPx().toInt().toDp() }
    val shrunkSize = minOf(buttonSize, (rowWidth - fullscreenSize) / CONTROL_BUTTON_COUNT).floorToPx()
    val shrunkSpacing = ((rowWidth - fullscreenSize - shrunkSize * CONTROL_BUTTON_COUNT) /
        (CONTROL_BUTTON_COUNT - 1)).coerceIn(0.dp, controlSpacing).floorToPx()
    val controls: @Composable (Dp, Dp) -> Unit = { size, icon ->
        PlayerControlButton(
            ClipIcons.SkipPrevious, R.string.feature_video_player_previous, uiState.hasPrevious, iconColors, size, icon, onPrevious,
        )
        PlayerControlButton(ClipIcons.Replay5, R.string.feature_video_player_rewind, uiState.opened, iconColors, size, icon) {
            onSkip(-SKIP_STEP_MS)
        }
        PlayerControlButton(
            icon = if (uiState.isPlaying) ClipIcons.Pause else ClipIcons.Play,
            description = if (uiState.isPlaying) R.string.feature_video_player_pause else R.string.feature_video_player_play,
            enabled = uiState.opened,
            colors = iconColors,
            buttonSize = size,
            iconSize = icon,
            onClick = onTogglePlayback,
        )
        PlayerControlButton(ClipIcons.Forward5, R.string.feature_video_player_forward, uiState.opened, iconColors, size, icon) {
            onSkip(SKIP_STEP_MS)
        }
        PlayerControlButton(
            ClipIcons.SkipNext, R.string.feature_video_player_next, uiState.hasNext, iconColors, size, icon, onNext,
        )
        PlayerControlButton(
            ClipIcons.HistoryBack, R.string.feature_video_player_history_back, uiState.canSeekBack, iconColors,
            size, icon, onSeekBack,
        )
        PlayerControlButton(
            ClipIcons.HistoryForward, R.string.feature_video_player_history_forward, uiState.canSeekForward,
            iconColors, size, icon, onSeekForward,
        )
    }
    val fullscreenButton: @Composable (Modifier) -> Unit = { modifier ->
        IconButton(onClick = onToggleFullscreen, colors = iconColors, modifier = modifier.size(fullscreenSize)) {
            Icon(
                imageVector = if (isFullscreen) ClipIcons.FullscreenExit else ClipIcons.Fullscreen,
                contentDescription = stringResource(
                    if (isFullscreen) R.string.feature_video_player_exit_fullscreen else R.string.feature_video_player_fullscreen,
                ),
            )
        }
    }
    if (fitsCentered) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(controlSpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) { controls(buttonSize, iconSize) }
            fullscreenButton(Modifier.align(Alignment.CenterEnd))
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(shrunkSpacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) { controls(shrunkSize, (iconSize * (shrunkSize / buttonSize)).floorToPx()) }
            fullscreenButton(Modifier)
        }
    }
}

@Composable
private fun PlayerControlButton(
    icon: ImageVector,
    @StringRes description: Int,
    enabled: Boolean,
    colors: IconButtonColors,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = Modifier.size(buttonSize),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(description),
            modifier = Modifier.size(iconSize),
        )
    }
}
