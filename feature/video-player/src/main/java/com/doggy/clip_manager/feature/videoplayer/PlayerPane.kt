package com.doggy.clip_manager.feature.videoplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.ui.ViewerFileActions
import com.doggy.clip_manager.feature.videoplayer.cover.CoverViewModel
import com.doggy.clip_manager.feature.videoplayer.cover.VideoCoverDialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val CONTROLS_AUTO_HIDE_MS = 5_000L
private const val SUBTITLE_POLL_MS = 50L

internal class PlayerHost(
    val sizeBytes: Long? = null,
    val queue: PlayQueue? = null,
    val fileActions: ViewerFileActions? = null,
    val infoEditor: FileInfoEditor? = null,
    val onStartEdit: ((path: String, durationUs: Long, range: ClipRange?) -> Unit)? = null,
    val onRename: (suspend (File, String) -> NameChange)? = null,
    val onSaveScene: ((FilePlace) -> Unit)? = null,
    val onSaveSound: ((file: File, audioStream: Int?) -> Unit)? = null,
    val mergeViewModel: @Composable () -> MergeViewModel = { hiltViewModel() },
    val coverViewModel: @Composable () -> CoverViewModel = { hiltViewModel() },
)

private enum class DialogKind { FILE_INFO, RENAME, MERGE, COVER }

private data class OpenDialog(val kind: DialogKind, val file: File)

@Stable
internal class PlayerSheets {
    var bookmarks by mutableStateOf(false)
    var quickMenu by mutableStateOf(false)
}

@Composable
internal fun PlayerPane(
    path: String?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    allowPictureInPicture: Boolean = false,
    host: PlayerHost = PlayerHost(),
    viewModel: PlayerViewModel = hiltViewModel(),
    metadataViewModel: MediaMetadataViewModel = hiltViewModel(),
) {
    HideSystemBars(hidden = isFullscreen)
    if (path == null) {
        SideEffect(viewModel::close)
        return
    }
    val onBack = onClose?.let { close -> if (isFullscreen) onToggleFullscreen else close }
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    LaunchedEffect(path, host.queue) { viewModel.open(path, host.queue) }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.pause()
            viewModel.saveProgress()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.pause()
        viewModel.saveProgress()
    }
    val fullscreen by rememberUpdatedState(isFullscreen)
    val toggleFullscreen by rememberUpdatedState(onToggleFullscreen)
    var fullscreenBeforePictureInPicture by remember { mutableStateOf(isFullscreen) }
    val pictureInPicture = if (!allowPictureInPicture) null else rememberPictureInPicture(
        videoAspect = viewModel.playback.display.aspectRatio,
        isPlaying = viewModel.playback.isPlaying,
        onTogglePlayback = viewModel::togglePlayback,
        onSkip = viewModel.seeking::skip,
        onActiveChange = { active ->
            if (active) fullscreenBeforePictureInPicture = fullscreen
            if (fullscreen != (active || fullscreenBeforePictureInPicture)) toggleFullscreen()
        },
    )
    val shownPath = viewModel.path ?: return
    key(viewModel.session) {
        Box(modifier) {
            PlayerContent(shownPath, viewModel, metadataViewModel, host, isFullscreen, onToggleFullscreen, onBack, pictureInPicture)
        }
    }
}

@Composable
private fun PlayerContent(
    path: String,
    viewModel: PlayerViewModel,
    metadataViewModel: MediaMetadataViewModel,
    host: PlayerHost,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: (() -> Unit)?,
    pictureInPicture: PictureInPicture?,
) {
    val playback = viewModel.playback
    val seeking = viewModel.seeking
    val tracks = viewModel.tracks
    val timeline = playback.timeline
    LaunchedEffect(timeline, playback.fileIndex) { metadataViewModel.show(timeline, playback.fileIndex) }
    val fingerprint by metadataViewModel.fingerprint.collectAsStateWithLifecycle()
    val isFavorite by metadataViewModel.isFavorite.collectAsStateWithLifecycle()
    val bookmarks by metadataViewModel.bookmarks.collectAsStateWithLifecycle()
    val background by viewModel.background.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val subtitleFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) tracks.addSubtitleFile { context.contentResolver.readSubtitleFile(uri) }
    }
    val subtitleFileFailure = tracks.fileFailure
    LaunchedEffect(subtitleFileFailure) {
        val failure = subtitleFileFailure ?: return@LaunchedEffect
        Toast.makeText(context, failure.message, Toast.LENGTH_SHORT).show()
        tracks.consumeFileFailure()
    }
    LaunchedEffect(playback.soundRefused) {
        if (!playback.soundRefused) return@LaunchedEffect
        Toast.makeText(context, R.string.feature_video_player_sound_refused, Toast.LENGTH_SHORT).show()
        playback.consumeSoundRefusal()
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionCount by remember { mutableIntStateOf(0) }
    fun touching(action: () -> Unit): () -> Unit = {
        action()
        interactionCount++
    }
    var dialog by remember { mutableStateOf<OpenDialog?>(null) }
    val sheets = remember { PlayerSheets() }
    fun opening(kind: DialogKind): () -> Unit = { dialog = OpenDialog(kind, File(path)) }

    val isPlaying = playback.isPlaying
    LaunchedEffect(seeking.isDragging, isPlaying) {
        if (seeking.isDragging) return@LaunchedEffect
        playback.refreshPosition()
        while (isPlaying) {
            if (playback.reachedEnd()) {
                snapshotFlow { dialog == null && !sheets.quickMenu && !sheets.bookmarks }.first { it }
                if (playback.reachedEnd()) viewModel.finish()
            }
            delay(playback.untilNextCheckMs())
            playback.refreshPosition()
        }
    }
    LaunchedEffect(controlsVisible, isPlaying, seeking.isDragging, interactionCount) {
        if (shouldAutoHide(controlsVisible, isPlaying, seeking.isDragging)) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }
    val sizeBytes by produceState(host.sizeBytes, host.sizeBytes, path) {
        value = host.sizeBytes ?: withContext(Dispatchers.IO) { File(path).length() }
    }

    val uiState = PlayerUiState(
        title = File(path).name,
        opened = playback.opened,
        videoAspectRatio = playback.display.aspectRatio,
        aspectMode = viewModel.settings.aspect,
        positionMs = playback.positionMs,
        durationMs = timeline.durationMs,
        isPlaying = isPlaying,
        controlsVisible = controlsVisible,
        sizeBytes = sizeBytes,
        isFavorite = isFavorite,
        bookmarks = bookmarks,
        metadataEnabled = fingerprint != null,
        canSeekBack = seeking.canBack,
        canSeekForward = seeking.canForward,
        hasPrevious = viewModel.hasPrevious,
        hasNext = viewModel.hasNext,
        repeatMode = viewModel.settings.repeat,
        shuffle = viewModel.settings.shuffle,
        tracks = tracks.choices,
        subtitleText = subtitleText(viewModel),
        subtitleLook = viewModel.settings.subtitles,
        speed = viewModel.speed,
        info = videoInfo(path, playback),
        pictureInPicture = pictureInPicture?.active == true,
        abRepeat = playback.abRepeat,
        groupPlace = if (timeline.files.size > 1) GroupPlace(playback.fileIndex + 1, timeline.files.size) else null,
        background = background,
    )
    PlayerPaneLayout(
        uiState = uiState,
        onToggleControls = { controlsVisible = !controlsVisible },
        onPrevious = viewModel::playPrevious,
        onNext = viewModel::playNext,
        onRepeatModeChange = { viewModel.change { copy(repeat = it) } },
        onShuffleChange = { viewModel.change { copy(shuffle = it) } },
        onAspectModeChange = { viewModel.change { copy(aspect = it) } },
        onAudioTrackChange = tracks::selectAudio,
        onSubtitleChange = tracks::chooseSubtitle,
        onSubtitleOffsetChange = { tracks.subtitleOffsetMs = it },
        onSubtitleLookChange = { edit -> viewModel.change { copy(subtitles = subtitles.edit()) } },
        onOpenSubtitleFile = { subtitleFilePicker.launch(arrayOf("*/*")) },
        fileActions = host.fileActions?.let { actions ->
            actions.copy(
                onDelete = {
                    viewModel.pause()
                    actions.onDelete()
                },
            )
        },
        fileMenu = FileMenu(
            onEditInfo = host.infoEditor?.let { opening(DialogKind.FILE_INFO) },
            onRename = host.onRename?.let { opening(DialogKind.RENAME) },
            onMerge = if (host.queue?.request is OpenRequest.Video) opening(DialogKind.MERGE) else null,
            onChangeCover = if (host.queue?.request is OpenRequest.Video && fingerprint != null) opening(DialogKind.COVER) else null,
            onSaveScene = host.onSaveScene?.takeIf { playback.opened }?.let { save -> { playback.shownFrame()?.let(save) } },
            onSaveSound = host.onSaveSound?.let { save -> { save(File(path), playback.player.audioTrack()) } },
        ),
        onSpeedChange = viewModel::changeSpeed,
        onTogglePlayback = touching(viewModel::togglePlayback),
        onSkip = { touching { seeking.skip(it) }() },
        onSeekChange = { seeking.drag(it.toLong()) },
        onSeekFinished = { touching { seeking.drop(it) }() },
        onSeekTo = { touching { seeking.to(it) }() },
        onSeekBack = touching(seeking::back),
        onSeekForward = touching(seeking::forward),
        isFullscreen = isFullscreen,
        onToggleFullscreen = onToggleFullscreen,
        onBack = onBack,
        onStartEdit = host.onStartEdit?.let { start ->
            { playback.file?.let { start(it.path, it.durationMs * 1_000L, playback.clipInShownFile()) } }
        },
        onToggleFavorite = metadataViewModel::toggleFavorite,
        bookmarkActions = BookmarkActions(metadataViewModel::addBookmark, metadataViewModel::renameBookmark, metadataViewModel::removeBookmark),
        abRepeatActions = AbRepeatActions(
            onOpen = playback::openAbRepeat,
            onMarkA = touching(playback::markA),
            onMarkB = touching(playback::markB),
            onClose = playback::clearAbRepeat,
        ),
        videoContent = { modifier -> PlayerSurface(playback.display.screens, modifier) },
        onEnterPictureInPicture = pictureInPicture?.enter,
        sheets = sheets,
    )
    if (!uiState.pictureInPicture) dialog?.let { PlayerDialog(it, viewModel, host, onDismiss = { dialog = null }) }
}

@Composable
private fun PlayerDialog(dialog: OpenDialog, viewModel: PlayerViewModel, host: PlayerHost, onDismiss: () -> Unit) {
    when (dialog.kind) {
        DialogKind.FILE_INFO -> host.infoEditor?.let { VideoInfoDialog(dialog.file, it, onDismiss) }
        DialogKind.RENAME -> host.onRename?.let { RenameVideoDialog(dialog.file, viewModel, it, onDismiss) }
        DialogKind.MERGE -> MergeVideosDialog(viewModel, host.mergeViewModel(), onDismiss)
        DialogKind.COVER -> VideoCoverDialog(viewModel.playback, host.coverViewModel(), onDismiss)
    }
}

@Composable
private fun subtitleText(viewModel: PlayerViewModel): String? {
    val playback = viewModel.playback
    val choices = viewModel.tracks.choices
    val isPlaying = playback.isPlaying
    val pausedAtMs = if (isPlaying) null else playback.positionMs
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(playback.player, choices.subtitle, choices.subtitleOffsetMs, choices.externalSubtitles, isPlaying, pausedAtMs) {
        if (choices.subtitle == SubtitleChoice.Off) {
            text = null
            return@LaunchedEffect
        }
        text = viewModel.tracks.subtitleNow()
        while (isPlaying) {
            delay(SUBTITLE_POLL_MS)
            text = viewModel.tracks.subtitleNow()
        }
    }
    return text
}

@Composable
private fun videoInfo(path: String, playback: TimelinePlayer): VideoInfo {
    val player = playback.player
    val durationMs = playback.file?.durationMs ?: 0L
    return remember(player, path, durationMs) { VideoInfo(path, player.videoWidth(), player.videoHeight(), durationMs) }
}
