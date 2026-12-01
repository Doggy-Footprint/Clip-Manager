package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import kotlinx.coroutines.delay

private const val POSITION_POLL_MS = 200L

internal data class AudioPaneState(
    val playback: PlaybackState,
    val positionMs: Long,
)

internal interface AudioControls {
    fun toggle()

    fun seekTo(positionMs: Long)
}

@Composable
internal fun AudioPlayerScreen(path: String, player: AudioPlayer, modifier: Modifier = Modifier) {
    LaunchedEffect(player, path) { player.load(path) }
    val playback = player.state
    var positionMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, playback) {
        positionMs = player.positionMs
        if (playback is PlaybackState.Playing) {
            while (true) {
                delay(POSITION_POLL_MS)
                positionMs = player.positionMs
            }
        }
    }
    val controls = remember(player) {
        object : AudioControls {
            override fun toggle() = player.toggle()

            override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
        }
    }
    AudioPlayerPane(AudioPaneState(playback, positionMs), controls, modifier)
}

@Composable
internal fun AudioPlayerPane(state: AudioPaneState, controls: AudioControls, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(ClipIcons.Audio, contentDescription = null)
        if (state.playback == PlaybackState.Error) {
            Text(stringResource(R.string.feature_audio_player_open_failed), modifier = Modifier.padding(16.dp))
        } else {
            SeekBar(state.playback, state.positionMs, controls::seekTo)
        }
        PlayButton(state.playback, controls::toggle)
    }
}

@Composable
private fun SeekBar(playback: PlaybackState, positionMs: Long, onSeek: (Long) -> Unit) {
    val durationMs = (playback as? PlaybackState.Loaded)?.durationMs ?: 0L
    var dragTargetMs by remember { mutableStateOf<Long?>(null) }
    Slider(
        value = (dragTargetMs ?: positionMs).coerceIn(0L, durationMs).toFloat(),
        valueRange = 0f..maxOf(durationMs, 1L).toFloat(),
        enabled = playback is PlaybackState.Loaded,
        onValueChange = { dragTargetMs = it.toLong() },
        onValueChangeFinished = {
            dragTargetMs?.let(onSeek)
            dragTargetMs = null
        },
        modifier = Modifier.fillMaxWidth(),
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
