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
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalExtensionNavigator.current
    ShowRequest(request, playback, navigator)
    val state by playback.state.collectAsStateWithLifecycle()
    val now = state?.takeIf { it.current.mediaId == request.mediaId }
    val metadata = now?.metadata ?: MediaMetadata.EMPTY
    val artwork = rememberEmbeddedArtwork(metadata)
    val positionMs by playback.positionMs.collectAsStateWithLifecycle(0L)
    val sleep by playback.sleepTimer.sleep.collectAsStateWithLifecycle()
    val coverPicker = rememberCoverPicker(covers)
    val floatingToggle = rememberFloatingToggle(floating)
    var bookmarksOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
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
                sleep = now?.let { SleepTools(sleep, trackLeftMs(it.playback, positionMs, it.speed)) },
            ),
            lines = now?.voice?.lines.orEmpty(),
            lineIndex = now?.lineIndex ?: -1,
        ),
        controls = playback,
        loadPicture = covers::bitmap,
        toolActions = TrackToolActions(
            onAddBookmark = playback::addBookmark,
            onOpenBookmarks = { bookmarksOpen = true },
            onOpenQueue = { queueOpen = true },
            onChooseCover = { now?.fingerprint?.let(coverPicker.choose) },
            onClearCover = { now?.fingerprint?.let(covers::clear) },
            onToggleFloating = floatingToggle.onToggle,
            onEditInfo = { editedPath = path },
            onChooseSubtitle = playback::chooseSubtitle,
            sleep = SleepActions(
                onStartIn = playback.sleepTimer::startIn,
                onStartAtTheEndOfTheTrack = playback.sleepTimer::startAtTheEndOfTheTrack,
                onCancel = playback.sleepTimer::cancel,
            ),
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
    state?.takeIf { queueOpen }?.let { playing ->
        QueueSheet(
            tracks = playing.tracks,
            currentId = playing.current.mediaId,
            shuffled = playing.shuffle,
            actions = QueueActions(
                onPlay = playback::play,
                onMove = { track, to -> playback.move(track, to).also { navigator.openEdited(playback.state.value, onClose) } },
                onRemove = { playback.remove(it).also { navigator.openEdited(playback.state.value, onClose) } },
            ),
            onDismiss = { queueOpen = false },
        )
    }
    editedPath?.let { infoEditor?.Content(it, MediaKind.AUDIO, onDismiss = { editedPath = null }) }
}

private fun ExtensionNavigator.openEdited(playing: NowPlaying?, onEmptied: () -> Unit) {
    if (playing == null) onEmptied() else open(playing.current, playing.queue)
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
