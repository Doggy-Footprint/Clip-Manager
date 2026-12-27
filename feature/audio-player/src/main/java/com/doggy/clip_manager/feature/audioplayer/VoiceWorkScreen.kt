package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.rememberViewerState
import kotlinx.coroutines.launch

private val LIST_MAX_WIDTH = 720.dp
private val LIST_SIDE_PADDING = 8.dp
private val ABOVE_THE_MINI_PLAYER = 144.dp

@Composable
internal fun VoiceWorkScreen(
    request: OpenRequest.File,
    playback: AudioPlayback,
    voices: VoiceArchives,
    library: TrackLibrary,
    covers: TrackCovers,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalExtensionNavigator.current
    val state = rememberViewerState(request.source) { voices.work(request.source) }
    val now by playback.state.collectAsStateWithLifecycle()
    ViewerFrame(state, onClose = navigator::closeOverlay, modifier = modifier, title = request.source.name) { work ->
        if (work.tracks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.feature_audio_player_work_empty)) }
        } else {
            VoiceWorkList(work, now?.current?.mediaId, library, covers::bitmap) { track -> navigator.open(track, work.tracks + request) }
        }
    }
}

@Composable
internal fun VoiceWorkList(work: VoiceWork, currentId: String?, library: TrackLibrary, loadPicture: LoadPicture, onPlay: (OpenRequest.File) -> Unit) {
    val bottom = if (currentId == null) 16.dp else ABOVE_THE_MINI_PLAYER
    LazyColumn(
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(start = LIST_SIDE_PADDING, end = LIST_SIDE_PADDING, bottom = bottom),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { WorkHeader(work, loadPicture) }
        itemsIndexed(work.tracks, key = { _, track -> track.mediaId }) { index, track ->
            TrackRow(index + 1, track, remember(track) { subtitlesIn(work, track) }, track.mediaId == currentId, library) { onPlay(track) }
        }
    }
}

@Composable
private fun WorkHeader(work: VoiceWork, loadPicture: LoadPicture) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.widthIn(max = LIST_MAX_WIDTH).fillMaxWidth().padding(horizontal = 16.dp - LIST_SIDE_PADDING, vertical = 16.dp),
    ) {
        CoverArt(remember(work) { work.pictures.take(1) }, embedded = null, turning = false, load = loadPicture, modifier = Modifier.size(96.dp))
        Text(stringResource(R.string.feature_audio_player_work_tracks, work.tracks.size), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun TrackRow(number: Int, track: OpenRequest.File, subtitles: List<Subtitle>, current: Boolean, library: TrackLibrary, onPlay: () -> Unit) {
    val scope = rememberCoroutineScope()
    val kept by remember(track) { library.observeFavorite(track.source) }.collectAsStateWithLifecycle(null)
    val folder = (track.source as? FileOperationSource.Archived)?.path?.folder.orEmpty()
    ListItem(
        headlineContent = { Text(track.source.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(listOf(folder, subtitleSummary(subtitles)).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (current) {
                    Icon(ClipIcons.Audio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                } else {
                    Text("$number", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        },
        trailingContent = {
            FavoriteButton(track.source.name, favorite = kept?.favorite == true, enabled = kept != null) {
                kept?.let { scope.launch { library.setFavorite(it.fingerprint, !it.favorite) } }
            }
        },
        colors = ListItemDefaults.colors(containerColor = if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        modifier = Modifier
            .widthIn(max = LIST_MAX_WIDTH)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onPlay)
            .semantics { selected = current },
    )
}

@Composable
private fun subtitleSummary(subtitles: List<Subtitle>): String {
    val languages = subtitles.mapNotNull { it.language }.distinct()
    return when {
        subtitles.isEmpty() -> stringResource(R.string.feature_audio_player_work_no_subtitle)
        languages.isEmpty() -> stringResource(R.string.feature_audio_player_work_subtitle)
        else -> stringResource(R.string.feature_audio_player_work_subtitle_languages, languages.joinToString(", ", transform = ::languageLabel))
    }
}

private fun subtitlesIn(work: VoiceWork, track: OpenRequest.File): List<Subtitle> =
    (track.source as? FileOperationSource.Archived)?.let { work.subtitlesOf(it.path) }.orEmpty()
