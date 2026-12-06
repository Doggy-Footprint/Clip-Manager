package com.doggy.clip_manager.feature.audioplayer

import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.FilledIconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.ui.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.math.BigDecimal

private const val POSITION_POLL_MS = 200L

internal const val SEEK_SLIDER_TAG = "audio_seek_slider"
internal const val ELAPSED_TIME_TAG = "audio_elapsed_time"
internal const val TOTAL_TIME_TAG = "audio_total_time"

internal data class AudioPaneState(
    val fileName: String,
    val tags: AudioTags,
    val playback: PlaybackState,
    val positionMs: Long,
    val canPrevious: Boolean,
    val canNext: Boolean,
    val repeat: RepeatMode,
    val shuffle: Boolean,
    val speed: Float,
)

internal interface AudioControls {
    fun toggle()

    fun seekTo(positionMs: Long)

    fun previous()

    fun next()

    fun cycleRepeat()

    fun toggleShuffle()

    fun setSpeed(speed: Float)
}

@OptIn(UnstableApi::class)
@Composable
internal fun AudioPlayerScreen(request: OpenRequest.File, player: Player, modifier: Modifier = Modifier) {
    val navigator = LocalExtensionNavigator.current
    val saved = rememberSavedResumePoint(player)
    LaunchedEffect(player, request) { player.show(navigator.audioQueue(request), request, saved) }
    DisposableEffect(player, navigator) {
        val follower = NavigatorFollowsPlayer(navigator)
        player.addListener(follower)
        onDispose { player.removeListener(follower) }
    }
    val snapshot = rememberSnapshot(player)
    val tags by produceState(AudioTags(), snapshot.metadata) {
        value = withContext(Dispatchers.Default) { audioTags(snapshot.metadata) }
    }
    var currentMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, snapshot) {
        currentMs = player.currentPosition
        while (snapshot.playback is PlaybackState.Playing) {
            delay(POSITION_POLL_MS)
            currentMs = player.currentPosition
        }
    }
    val controls = object : AudioControls {
        override fun toggle() {
            Util.handlePlayPauseButtonAction(player)
        }

        override fun seekTo(positionMs: Long) {
            if (player.playbackState == Player.STATE_ENDED) player.pause()
            player.seekTo(positionMs)
            currentMs = positionMs
        }

        override fun previous() = player.seekToPrevious()

        override fun next() = player.seekToNext()

        override fun cycleRepeat() {
            player.repeatMode = RepeatMode.of(player.repeatMode).next().playerMode
        }

        override fun toggleShuffle() {
            player.shuffleModeEnabled = !player.shuffleModeEnabled
        }

        override fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)
    }
    val state = AudioPaneState(
        fileName = request.source.name,
        tags = tags,
        playback = snapshot.playback,
        positionMs = currentMs,
        canPrevious = snapshot.canPrevious,
        canNext = snapshot.canNext,
        repeat = snapshot.repeat,
        shuffle = snapshot.shuffle,
        speed = snapshot.speed,
    )
    AudioPlayerPane(state, controls, modifier)
}

@Composable
internal fun AudioPlayerPane(state: AudioPaneState, controls: AudioControls, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 560.dp).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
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
            Transport(state, controls)
            SpeedButton(state.speed, controls::setSpeed)
        }
    }
}

@Composable
private fun Transport(state: AudioPaneState, controls: AudioControls) {
    Row(
        Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TransportToggle(state.shuffle, controls::toggleShuffle) {
            Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.feature_audio_player_shuffle))
        }
        IconButton(onClick = controls::previous, enabled = state.canPrevious) {
            Icon(ClipIcons.SkipPrevious, contentDescription = stringResource(R.string.feature_audio_player_previous))
        }
        PlayButton(state.playback, controls::toggle)
        IconButton(onClick = controls::next, enabled = state.canNext) {
            Icon(ClipIcons.SkipNext, contentDescription = stringResource(R.string.feature_audio_player_next))
        }
        RepeatButton(state.repeat, controls::cycleRepeat)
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
private fun RepeatButton(repeat: RepeatMode, onClick: () -> Unit) {
    val (icon, label) = when (repeat) {
        RepeatMode.OFF -> Icons.Rounded.Repeat to R.string.feature_audio_player_repeat_off
        RepeatMode.ALL -> Icons.Rounded.Repeat to R.string.feature_audio_player_repeat_all
        RepeatMode.ONE -> Icons.Rounded.RepeatOne to R.string.feature_audio_player_repeat_one
    }
    TransportToggle(checked = repeat != RepeatMode.OFF, onToggle = onClick) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

@Composable
private fun TransportToggle(checked: Boolean, onToggle: () -> Unit, icon: @Composable () -> Unit) {
    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = { onToggle() },
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        content = icon,
    )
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
    FilledIconButton(onClick = onToggle, enabled = playback is PlaybackState.Loaded, modifier = Modifier.size(64.dp)) {
        Icon(
            if (playing) ClipIcons.Pause else ClipIcons.Play,
            contentDescription = stringResource(if (playing) R.string.feature_audio_player_pause else R.string.feature_audio_player_play),
            modifier = Modifier.size(32.dp),
        )
    }
}
