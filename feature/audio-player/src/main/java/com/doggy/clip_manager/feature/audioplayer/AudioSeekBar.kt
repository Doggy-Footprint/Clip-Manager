package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.ui.formatTime
import kotlin.math.abs

internal const val SEEK_SLIDER_TAG = "audio_seek_slider"
internal const val ELAPSED_TIME_TAG = "audio_elapsed_time"
internal const val TOTAL_TIME_TAG = "audio_total_time"
internal const val BOOKMARK_MARKER_TAG = "audio_bookmark_marker"

private val MARKER_WIDTH = 3.dp
private val SNAP_REACH_MS = 2_000L..6_000L

internal fun snappedToBookmark(positionMs: Long, durationMs: Long, bookmarks: List<Bookmark>): Long {
    val reachMs = (durationMs / 25).coerceIn(SNAP_REACH_MS)
    return bookmarks.map { it.position }.minByOrNull { abs(it - positionMs) }?.takeIf { abs(it - positionMs) <= reachMs } ?: positionMs
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioSeekBar(playback: PlaybackState, positionMs: Long, bookmarks: List<Bookmark>, onSeek: (Long) -> Unit) {
    val durationMs = (playback as? PlaybackState.Loaded)?.durationMs ?: 0L
    var dragTargetMs by remember { mutableStateOf<Long?>(null) }
    val shownMs = (dragTargetMs ?: positionMs).coerceIn(0L, durationMs)
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = shownMs.toFloat(),
            valueRange = 0f..maxOf(durationMs, 1L).toFloat(),
            enabled = playback is PlaybackState.Loaded,
            onValueChange = { dragTargetMs = it.toLong() },
            onValueChangeFinished = {
                dragTargetMs?.let { onSeek(snappedToBookmark(it, durationMs, bookmarks)) }
                dragTargetMs = null
            },
            track = { slider ->
                Box {
                    SliderDefaults.Track(slider, enabled = playback is PlaybackState.Loaded)
                    if (durationMs > 0) BookmarkMarkers(bookmarks, shownMs, durationMs, Modifier.matchParentSize())
                }
            },
            modifier = Modifier.fillMaxWidth().testTag(SEEK_SLIDER_TAG),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TimeLabel(shownMs, ELAPSED_TIME_TAG)
            TimeLabel(durationMs, TOTAL_TIME_TAG)
        }
    }
}

@Composable
private fun BookmarkMarkers(bookmarks: List<Bookmark>, playedMs: Long, durationMs: Long, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        bookmarks.forEach { bookmark ->
            val fraction = (bookmark.position.toFloat() / durationMs).coerceIn(0f, 1f)
            val played = bookmark.position <= playedMs
            Box(
                Modifier
                    .offset(x = maxWidth * fraction - MARKER_WIDTH / 2)
                    .width(MARKER_WIDTH)
                    .fillMaxHeight()
                    .background(if (played) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                    .testTag(BOOKMARK_MARKER_TAG),
            )
        }
    }
}

@Composable
private fun TimeLabel(ms: Long, tag: String) {
    Text(
        formatTime(ms),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(tag),
    )
}
