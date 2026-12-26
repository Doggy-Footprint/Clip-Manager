package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private val SHORT_PANE = 400.dp
private val SHORT_PANE_WITH_LINES = 560.dp
private val TALL_LINES = 168.dp
private val LEAST_SHORT_LINES = 104.dp
private val SHORT_PANE_WITHOUT_ITS_LINES = 300.dp
private val SHORT_ART = 64.dp
private val SHORT_ART_LEAVING_ROOM_FOR_LINES = 48.dp
private val NARROW_PANE = 320.dp
private val OPENING_NOTICE_DELAY = 400.milliseconds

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
    val covers: List<FileOperationSource> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val tools: TrackTools = TrackTools(),
    val lines: List<SubtitleLine> = emptyList(),
    val lineIndex: Int = -1,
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

@Composable
internal fun AudioPlayerPane(
    state: AudioPaneState,
    controls: AudioControls,
    loadPicture: LoadPicture,
    modifier: Modifier = Modifier,
    toolActions: TrackToolActions = TrackToolActions(),
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val short = maxHeight < if (state.lines.isEmpty()) SHORT_PANE else SHORT_PANE_WITH_LINES
        val linesHeight = if (short) (maxHeight - SHORT_PANE_WITHOUT_ITS_LINES).coerceAtLeast(LEAST_SHORT_LINES) else TALL_LINES
        val cramped = state.lines.isNotEmpty() && linesHeight == LEAST_SHORT_LINES
        val sidePadding = if (maxWidth < NARROW_PANE) 12.dp else 24.dp
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .then(if (short) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = sidePadding, vertical = if (short) 8.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (short) {
                ShortHeader(state, loadPicture, if (cramped) SHORT_ART_LEAVING_ROOM_FOR_LINES else SHORT_ART)
            } else {
                TallHeader(state, loadPicture)
            }
            if (state.lines.isNotEmpty()) {
                SubtitleLineList(
                    state.lines,
                    state.lineIndex,
                    if (short) LineRows.TIGHT else LineRows.ROOMY,
                    onSeek = controls::seekTo,
                    modifier = Modifier.fillMaxWidth().height(linesHeight),
                )
            }
            if (state.playback == PlaybackState.Error) {
                Text(stringResource(R.string.feature_audio_player_open_failed), modifier = Modifier.padding(16.dp))
            } else {
                AudioSeekBar(state.playback, state.positionMs, state.bookmarks, controls::seekTo)
            }
            Transport(state, controls)
            TrackToolRow(state.speed, controls::setSpeed, state.tools, toolActions)
        }
    }
}

@Composable
private fun ColumnScope.TallHeader(state: AudioPaneState, loadPicture: LoadPicture) {
    Art(state, loadPicture, Modifier.weight(1f, fill = false).sizeIn(maxWidth = 280.dp, maxHeight = 280.dp).aspectRatio(1f))
    Spacer(Modifier.height(24.dp))
    TitleAndByline(state.tags, state.fileName, TextAlign.Center)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ShortHeader(state: AudioPaneState, loadPicture: LoadPicture, artSize: Dp) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Art(state, loadPicture, Modifier.size(artSize))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { TitleAndByline(state.tags, state.fileName, TextAlign.Start) }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Art(state: AudioPaneState, loadPicture: LoadPicture, modifier: Modifier) =
    CoverArt(state.covers, state.tags.artwork, turning = state.playback is PlaybackState.Playing, load = loadPicture, modifier = modifier)

@Composable
private fun TitleAndByline(tags: AudioTags, fileName: String, align: TextAlign) {
    Text(
        tags.titleOr(fileName),
        style = MaterialTheme.typography.titleLarge,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    tags.byline?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Transport(state: AudioPaneState, controls: AudioControls) {
    Row(
        Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StateToggle(state.shuffle, controls::toggleShuffle) {
            Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.feature_audio_player_shuffle))
        }
        SkipButton(SkipTo.PREVIOUS, state.canPrevious, controls::previous)
        PlayButton(state.playback, controls::toggle)
        SkipButton(SkipTo.NEXT, state.canNext, controls::next)
        RepeatButton(state.repeat, controls::cycleRepeat)
    }
}

internal enum class SkipTo { PREVIOUS, NEXT }

@Composable
internal fun SkipButton(target: SkipTo, enabled: Boolean, onClick: () -> Unit) {
    val (icon, label) = when (target) {
        SkipTo.PREVIOUS -> ClipIcons.SkipPrevious to R.string.feature_audio_player_previous
        SkipTo.NEXT -> ClipIcons.SkipNext to R.string.feature_audio_player_next
    }
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = stringResource(label)) }
}

@Composable
private fun RepeatButton(repeat: RepeatMode, onClick: () -> Unit) {
    val (icon, label) = when (repeat) {
        RepeatMode.OFF -> Icons.Rounded.Repeat to R.string.feature_audio_player_repeat_off
        RepeatMode.ALL -> Icons.Rounded.Repeat to R.string.feature_audio_player_repeat_all
        RepeatMode.ONE -> Icons.Rounded.RepeatOne to R.string.feature_audio_player_repeat_one
    }
    StateToggle(checked = repeat != RepeatMode.OFF, onToggle = onClick) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

@Composable
internal fun StateToggle(checked: Boolean, onToggle: () -> Unit, icon: @Composable () -> Unit) {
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
private fun PlayButton(playback: PlaybackState, onToggle: () -> Unit) {
    FilledIconButton(onClick = onToggle, enabled = playback is PlaybackState.Loaded, modifier = Modifier.size(64.dp)) {
        PlayPauseIcon(playback, Modifier.size(32.dp))
    }
}

@Composable
internal fun PlayPauseIcon(playback: PlaybackState, modifier: Modifier = Modifier) {
    if (takesLong(playback == PlaybackState.Preparing)) {
        val opening = stringResource(R.string.feature_audio_player_opening)
        CircularProgressIndicator(modifier.size(24.dp).semantics { contentDescription = opening })
        return
    }
    val playing = playback is PlaybackState.Playing
    Icon(
        if (playing) ClipIcons.Pause else ClipIcons.Play,
        contentDescription = stringResource(if (playing) R.string.feature_audio_player_pause else R.string.feature_audio_player_play),
        modifier = modifier,
    )
}

@Composable
private fun takesLong(waiting: Boolean): Boolean {
    val shown by produceState(false, waiting) {
        value = false
        if (waiting) {
            delay(OPENING_NOTICE_DELAY)
            value = true
        }
    }
    return shown && waiting
}
