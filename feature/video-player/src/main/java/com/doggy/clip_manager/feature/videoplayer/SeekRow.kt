package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import com.doggy.clip_manager.core.ui.formatTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeekRow(uiState: PlayerUiState, onSeekChange: (positionMs: Float) -> Unit, onSeekFinished: (positionMs: Long) -> Unit) {
    val snapReachPx = with(LocalDensity.current) { dimensionResource(R.dimen.feature_video_player_bookmark_snap_reach).toPx() }
    val valueMax = if (uiState.durationMs > 0) uiState.durationMs.toFloat() else 1f
    var trackWidthPx by remember { mutableIntStateOf(0) }
    var soughtMs by remember { mutableFloatStateOf(0f) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        TimeText(uiState.positionMs)
        Spacer(Modifier.width(dimensionResource(R.dimen.feature_video_player_seek_time_spacing)))
        Slider(
            value = uiState.positionMs.toFloat(),
            valueRange = 0f..valueMax,
            enabled = uiState.opened,
            onValueChange = {
                soughtMs = it
                onSeekChange(it)
            },
            onValueChangeFinished = {
                val scale = SeekScale(uiState.durationMs, trackWidthPx)
                onSeekFinished(snapToBookmark(soughtMs.toLong(), uiState.bookmarks.map { it.position }, scale, snapReachPx))
            },
            thumb = { Spacer(Modifier.size(dimensionResource(R.dimen.feature_video_player_seek_thumb_size))) },
            track = { SeekTrack(uiState, valueMax, Modifier.onSizeChanged { trackWidthPx = it.width }) },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(dimensionResource(R.dimen.feature_video_player_seek_time_spacing)))
        TimeText(uiState.durationMs)
    }
}

@Composable
private fun TimeText(ms: Long) {
    Text(text = formatTime(ms), style = MaterialTheme.typography.bodySmall, color = colorResource(R.color.feature_video_player_content))
}

@Composable
private fun SeekTrack(uiState: PlayerUiState, valueMax: Float, modifier: Modifier) {
    val contentColor = colorResource(R.color.feature_video_player_content)
    val inactiveColor = colorResource(R.color.feature_video_player_seek_inactive)
    val markerColor = colorResource(R.color.feature_video_player_bookmark_marker)
    val rangeColor = colorResource(R.color.feature_video_player_ab_range)
    val thumbSize = dimensionResource(R.dimen.feature_video_player_seek_thumb_size)
    val trackHeight = dimensionResource(R.dimen.feature_video_player_seek_track_height)
    val markerWidth = dimensionResource(R.dimen.feature_video_player_bookmark_marker_width)
    val markerHeight = dimensionResource(R.dimen.feature_video_player_bookmark_marker_height)
    fun fractionOf(ms: Long): Float = (ms / valueMax).coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(maxOf(trackHeight, markerHeight)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(trackHeight)) {
            val filled = fractionOf(uiState.positionMs)
            drawSpan(inactiveColor, 0f, 1f)
            drawSpan(contentColor, 0f, filled)
            uiState.abRepeat.pointA?.let { a ->
                drawSpan(rangeColor, fractionOf(a), fractionOf(uiState.abRepeat.pointB ?: maxOf(a, uiState.positionMs)))
            }
            drawCircle(contentColor, thumbSize.toPx() / 2, Offset(size.width * filled, size.height / 2))
        }
        uiState.bookmarks.forEach { bookmark ->
            Box(
                Modifier
                    .offset(x = maxWidth * fractionOf(bookmark.position) - markerWidth / 2)
                    .size(markerWidth, markerHeight)
                    .background(markerColor)
                    .testTag("bookmarkMarker"),
            )
        }
        listOfNotNull(uiState.abRepeat.pointA, uiState.abRepeat.pointB).forEach { point ->
            Box(
                Modifier
                    .offset(x = maxWidth * fractionOf(point) - markerWidth / 2)
                    .size(markerWidth, markerHeight)
                    .background(rangeColor),
            )
        }
    }
}

private fun DrawScope.drawSpan(color: Color, from: Float, to: Float) =
    drawLine(color, Offset(size.width * from, size.height / 2), Offset(size.width * to, size.height / 2), size.height)
