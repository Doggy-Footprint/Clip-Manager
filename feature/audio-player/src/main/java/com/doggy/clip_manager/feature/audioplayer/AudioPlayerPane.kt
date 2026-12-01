package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.formatTime
import kotlinx.coroutines.delay

private const val POSITION_POLL_MS = 200L

internal const val SEEK_SLIDER_TAG = "audio_seek_slider"
internal const val ELAPSED_TIME_TAG = "audio_elapsed_time"
internal const val TOTAL_TIME_TAG = "audio_total_time"

internal data class AudioPaneState(
    val fileName: String,
    val tags: AudioTags,
    val playback: PlaybackState,
    val positionMs: Long,
)

internal interface AudioControls {
    fun toggle()

    fun seekTo(positionMs: Long)
}

@Composable
internal fun AudioPlayerScreen(
    path: String,
    fileName: String,
    player: AudioPlayer,
    modifier: Modifier = Modifier,
    readTags: suspend (String) -> AudioTags = ::readAudioTags,
) {
    LaunchedEffect(player, path) { player.load(path) }
    val tags by produceState(AudioTags(), path) { value = readTags(path) }
    val playback = player.state
    var currentMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, playback) {
        currentMs = player.positionMs
        if (playback is PlaybackState.Playing) {
            while (true) {
                delay(POSITION_POLL_MS)
                currentMs = player.positionMs
            }
        }
    }
    val controls = remember(player) {
        object : AudioControls {
            override fun toggle() = player.toggle()

            override fun seekTo(positionMs: Long) {
                player.seekTo(positionMs)
                currentMs = positionMs
            }
        }
    }
    AudioPlayerPane(AudioPaneState(fileName, tags, playback, currentMs), controls, modifier)
}

@Composable
internal fun AudioPlayerPane(state: AudioPaneState, controls: AudioControls, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Artwork(state.tags.artwork)
        Spacer(Modifier.height(24.dp))
        Text(
            state.tags.titleOr(state.fileName),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        state.tags.byline?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(16.dp))
        if (state.playback == PlaybackState.Error) {
            Text(stringResource(R.string.feature_audio_player_open_failed), modifier = Modifier.padding(16.dp))
        } else {
            SeekBar(state.playback, state.positionMs, controls::seekTo)
        }
        PlayButton(state.playback, controls::toggle)
    }
}

@Composable
private fun ColumnScope.Artwork(artwork: ImageBitmap?) {
    val frame = Modifier
        .weight(1f, fill = false)
        .sizeIn(maxWidth = 280.dp, maxHeight = 280.dp)
        .aspectRatio(1f)
        .clip(MaterialTheme.shapes.large)
    if (artwork != null) {
        Image(
            artwork,
            contentDescription = stringResource(R.string.feature_audio_player_artwork),
            contentScale = ContentScale.Crop,
            modifier = frame,
        )
    } else {
        Box(frame.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(
                ClipIcons.Audio,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxSize(0.4f),
            )
        }
    }
}

@Composable
private fun SeekBar(playback: PlaybackState, positionMs: Long, onSeek: (Long) -> Unit) {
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
                dragTargetMs?.let(onSeek)
                dragTargetMs = null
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
private fun TimeLabel(ms: Long, tag: String) {
    Text(
        formatTime(ms),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun PlayButton(playback: PlaybackState, onToggle: () -> Unit) {
    val playing = playback is PlaybackState.Playing
    IconButton(onClick = onToggle, enabled = playback is PlaybackState.Loaded) {
        Icon(
            if (playing) ClipIcons.Pause else ClipIcons.Play,
            contentDescription = stringResource(if (playing) R.string.feature_audio_player_pause else R.string.feature_audio_player_play),
        )
    }
}
