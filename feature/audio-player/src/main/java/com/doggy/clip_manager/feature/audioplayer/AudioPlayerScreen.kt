package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaMetadata
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind

@Composable
internal fun AudioPlayerScreen(
    request: OpenRequest.File,
    playback: AudioPlayback,
    covers: TrackCovers,
    floating: FloatingSwitch,
    infoEditor: FileInfoEditor?,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalExtensionNavigator.current
    ShowRequest(request, playback, navigator)
    val state by playback.state.collectAsStateWithLifecycle()
    val now = state?.takeIf { it.current.mediaId == request.mediaId }
    val metadata = now?.metadata ?: MediaMetadata.EMPTY
    val artwork = rememberEmbeddedArtwork(metadata)
    val positionMs by playback.positionMs.collectAsStateWithLifecycle(0L)
    val coverPicker = rememberCoverPicker(covers)
    val floatingToggle = rememberFloatingToggle(floating)
    var bookmarksOpen by rememberSaveable { mutableStateOf(false) }
    var editedPath by rememberSaveable { mutableStateOf<String?>(null) }
    val path = (request.source as? FileOperationSource.Local)?.file?.path
    AudioPlayerPane(
        state = AudioPaneState(
            fileName = request.source.name,
            tags = audioTags(metadata, artwork),
            playback = now?.playback ?: PlaybackState.Preparing,
            positionMs = positionMs,
            canPrevious = now?.canPrevious == true,
            canNext = now?.canNext == true,
            repeat = now?.repeat ?: RepeatMode.OFF,
            shuffle = now?.shuffle == true,
            speed = now?.speed ?: 1f,
            covers = now?.pictures.orEmpty(),
            bookmarks = now?.details?.bookmarks.orEmpty(),
            tools = TrackTools(
                canKeepInfo = now?.fingerprint != null,
                hasCover = now?.details?.hasCover == true,
                changingCover = coverPicker.changing,
                floating = floatingToggle.on,
                canEditInfo = infoEditor != null && path != null,
                subtitles = now?.voice?.subtitles.orEmpty(),
                subtitle = now?.voice?.subtitle,
            ),
            lines = now?.voice?.lines.orEmpty(),
            lineIndex = now?.lineIndex ?: -1,
        ),
        controls = playback,
        loadPicture = covers::bitmap,
        toolActions = TrackToolActions(
            onAddBookmark = playback::addBookmark,
            onOpenBookmarks = { bookmarksOpen = true },
            onChooseCover = { now?.fingerprint?.let(coverPicker.choose) },
            onClearCover = { now?.fingerprint?.let(covers::clear) },
            onToggleFloating = floatingToggle.onToggle,
            onEditInfo = { editedPath = path },
            onChooseSubtitle = playback::chooseSubtitle,
        ),
        modifier = modifier,
    )
    if (bookmarksOpen) {
        BookmarkSheet(
            bookmarks = now?.details?.bookmarks.orEmpty(),
            onSeek = playback::seekTo,
            onRename = playback::renameBookmark,
            onRemove = playback::removeBookmark,
            onDismiss = { bookmarksOpen = false },
        )
    }
    editedPath?.let { infoEditor?.Content(it, MediaKind.AUDIO, onDismiss = { editedPath = null }) }
}

@Composable
private fun ShowRequest(request: OpenRequest.File, playback: AudioPlayback, navigator: ExtensionNavigator) {
    val saved = rememberSavedResumePoint(playback)
    LaunchedEffect(playback, request) { playback.show(navigator.audioQueue(request), request, saved) }
    val showing by playback.state.collectAsStateWithLifecycle()
    val player = showing?.let { playback.player }
    DisposableEffect(player, navigator) {
        val follower = NavigatorFollowsPlayer(navigator)
        player?.addListener(follower)
        onDispose { player?.removeListener(follower) }
    }
}
