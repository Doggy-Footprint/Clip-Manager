package com.doggy.clip_manager.feature.videoplayer

import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.ui.ViewerFileActions
import com.doggy.clip_manager.feature.videoplayer.engine.NativePlayer
import com.doggy.clip_manager.feature.videoplayer.engine.ScrubThrottle
import com.doggy.clip_manager.feature.videoplayer.engine.SeekHistory
import com.doggy.clip_manager.feature.videoplayer.engine.SeekMode
import kotlinx.coroutines.delay
import java.io.File

private const val CONTROLS_AUTO_HIDE_MS = 5_000L
private const val SUBTITLE_POLL_MS = 50L
private const val POSITION_POLL_MS = 200L

@Composable
internal fun PlayerPane(
    path: String?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onStartEdit: ((durationUs: Long) -> Unit)? = null,
    sizeBytes: Long? = null,
    queue: PlayQueue? = null,
    fileActions: ViewerFileActions? = null,
    allowPictureInPicture: Boolean = false,
    viewModel: PlayerViewModel = hiltViewModel(),
    metadataViewModel: MediaMetadataViewModel = hiltViewModel(),
) {
    HideSystemBars(hidden = isFullscreen)
    if (path == null) {
        SideEffect(viewModel::close)
        EmptyState(
            icon = ClipIcons.Video,
            title = stringResource(R.string.feature_video_player_empty_title),
            modifier = modifier,
        )
        return
    }
    val onBack = onClose?.let { close -> if (isFullscreen) onToggleFullscreen else close }
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    LaunchedEffect(path) {
        viewModel.open(path)
        metadataViewModel.bind(path, MediaKind.VIDEO)
    }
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
        videoAspect = viewModel.videoAspectRatio,
        isPlaying = viewModel.isPlaying,
        onTogglePlayback = viewModel::togglePlayback,
        onActiveChange = { active ->
            if (active) fullscreenBeforePictureInPicture = fullscreen
            if (fullscreen != (active || fullscreenBeforePictureInPicture)) toggleFullscreen()
        },
    )
    val currentPath = viewModel.path ?: return
    key(currentPath) {
        Box(modifier) {
            PlayerContent(
                viewModel, metadataViewModel, sizeBytes, queue, fileActions, isFullscreen, onToggleFullscreen, onBack, onStartEdit, pictureInPicture,
            )
        }
    }
}

@Composable
private fun PlayerContent(
    viewModel: PlayerViewModel,
    metadataViewModel: MediaMetadataViewModel,
    sizeBytes: Long?,
    queue: PlayQueue?,
    fileActions: ViewerFileActions?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: (() -> Unit)?,
    onStartEdit: ((durationUs: Long) -> Unit)?,
    pictureInPicture: PictureInPicture?,
) {
    val player = viewModel.player
    val durationMs = viewModel.durationMs
    val scrubThrottle = remember { ScrubThrottle() }
    val seekHistory = remember { SeekHistory() }
    val gestureRecorder = remember { SeekGestureRecorder(seekHistory) }
    var canSeekBack by remember { mutableStateOf(false) }
    var canSeekForward by remember { mutableStateOf(false) }
    val fingerprint by metadataViewModel.fingerprint.collectAsStateWithLifecycle()
    val isFavorite by metadataViewModel.isFavorite.collectAsStateWithLifecycle()
    val bookmarks by metadataViewModel.bookmarks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val aspectPreference = remember(context) { AspectModePreference(context) }
    var aspectMode by remember { mutableStateOf(aspectPreference.mode) }
    val subtitleFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addSubtitleFile { context.contentResolver.readSubtitleFile(uri) }
    }
    val subtitleFileFailure = viewModel.subtitleFileFailure
    LaunchedEffect(subtitleFileFailure) {
        val failure = subtitleFileFailure ?: return@LaunchedEffect
        Toast.makeText(context, failure.message, Toast.LENGTH_SHORT).show()
        viewModel.consumeSubtitleFileFailure()
    }

    LaunchedEffect(viewModel.resumedAtMs) {
        if (viewModel.resumedAtMs == null) return@LaunchedEffect
        seekHistory.record(0)
        canSeekBack = seekHistory.canBack
        canSeekForward = seekHistory.canForward
    }

    var sliderPositionMs by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var wasPlayingBeforeDrag by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionCount by remember { mutableIntStateOf(0) }

    val isPlaying = viewModel.isPlaying
    LaunchedEffect(isDragging, isPlaying) {
        if (isDragging) return@LaunchedEffect
        sliderPositionMs = player.positionMs().toFloat()
        while (isPlaying) {
            if (player.isEnded()) viewModel.finish(queue)
            delay(POSITION_POLL_MS)
            sliderPositionMs = player.positionMs().toFloat()
        }
    }

    val trackChoices = viewModel.trackChoices
    var subtitleText by remember { mutableStateOf<String?>(null) }
    val pausedAtMs = if (isPlaying) null else sliderPositionMs.toLong()
    LaunchedEffect(trackChoices.subtitle, trackChoices.subtitleOffsetMs, trackChoices.externalSubtitles, isPlaying, pausedAtMs) {
        if (trackChoices.subtitle == SubtitleChoice.Off) {
            subtitleText = null
            return@LaunchedEffect
        }
        subtitleText = viewModel.subtitleAt(player.positionMs())
        while (isPlaying) {
            delay(SUBTITLE_POLL_MS)
            subtitleText = viewModel.subtitleAt(player.positionMs())
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isDragging, interactionCount) {
        if (shouldAutoHide(controlsVisible, isPlaying, isDragging)) {
            delay(CONTROLS_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    val uiState = PlayerUiState(
        title = File(viewModel.path.orEmpty()).name,
        opened = viewModel.opened,
        videoAspectRatio = viewModel.videoAspectRatio,
        aspectMode = aspectMode,
        positionMs = sliderPositionMs.toLong(),
        durationMs = durationMs,
        isPlaying = isPlaying,
        controlsVisible = controlsVisible,
        sizeBytes = sizeBytes ?: remember(viewModel.path) { File(viewModel.path.orEmpty()).length() },
        isFavorite = isFavorite,
        bookmarks = bookmarks,
        metadataEnabled = fingerprint != null,
        canSeekBack = canSeekBack,
        canSeekForward = canSeekForward,
        hasPrevious = queue?.has(-1) == true,
        hasNext = queue?.has(1) == true,
        repeatMode = viewModel.repeatMode,
        tracks = trackChoices,
        subtitleText = subtitleText,
        speed = viewModel.speed,
        info = remember(player) { VideoInfo(viewModel.path.orEmpty(), player.videoWidth(), player.videoHeight()) },
        pictureInPicture = pictureInPicture?.active == true,
    )

    PlayerPaneLayout(
        uiState = uiState,
        onToggleControls = { controlsVisible = !controlsVisible },
        onPrevious = { queue?.move(-1) },
        onNext = { queue?.move(1) },
        onRepeatModeChange = { viewModel.repeatMode = it },
        onAudioTrackChange = viewModel::selectAudioTrack,
        onSubtitleChange = { viewModel.subtitleChoice = it },
        onSubtitleOffsetChange = { viewModel.subtitleOffsetMs = it },
        onOpenSubtitleFile = { subtitleFilePicker.launch(arrayOf("*/*")) },
        fileActions = fileActions?.let { actions ->
            actions.copy(
                onDelete = {
                    viewModel.pause()
                    actions.onDelete()
                },
            )
        },
        onSpeedChange = viewModel::changeSpeed,
        onAspectModeChange = { mode ->
            aspectMode = mode
            aspectPreference.mode = mode
        },
        onTogglePlayback = {
            viewModel.togglePlayback()
            interactionCount++
        },
        onSkip = { deltaMs ->
            val target = skipTargetMs(player.positionMs(), deltaMs, durationMs)
            player.seekTo(target, SeekMode.EXACT)
            sliderPositionMs = target.toFloat()
            interactionCount++
        },
        onSeekChange = { positionMs ->
            if (!isDragging) {
                isDragging = true
                gestureRecorder.onGestureStart(player.positionMs())
                wasPlayingBeforeDrag = viewModel.isPlaying
                viewModel.pause()
                scrubThrottle.onDragStart()
            }
            gestureRecorder.onChange()
            sliderPositionMs = positionMs
            val throttled = scrubThrottle.onDrag(positionMs.toLong())
            if (throttled != null) {
                player.seekTo(throttled, SeekMode.SCRUB)
            }
        },
        isFullscreen = isFullscreen,
        onToggleFullscreen = onToggleFullscreen,
        onBack = onBack,
        onStartEdit = onStartEdit?.let { start -> { start(durationMs * 1_000L) } },
        onSeekFinished = {
            player.seekTo(sliderPositionMs.toLong(), SeekMode.EXACT)
            scrubThrottle.onDragEnd()
            isDragging = false
            gestureRecorder.onFinished()
            canSeekBack = seekHistory.canBack
            canSeekForward = seekHistory.canForward
            if (wasPlayingBeforeDrag) viewModel.play()
            interactionCount++
        },
        onToggleFavorite = metadataViewModel::toggleFavorite,
        onAddBookmark = metadataViewModel::addBookmark,
        onRemoveBookmark = metadataViewModel::removeBookmark,
        onSeekTo = { positionMs ->
            val target = positionMs.coerceIn(0L, maxOf(durationMs, 0L))
            player.seekTo(target, SeekMode.EXACT)
            sliderPositionMs = target.toFloat()
            interactionCount++
        },
        onSeekBack = {
            seekHistory.back(player.positionMs())?.let { target ->
                player.seekTo(target, SeekMode.EXACT)
                sliderPositionMs = target.toFloat()
            }
            canSeekBack = seekHistory.canBack
            canSeekForward = seekHistory.canForward
            interactionCount++
        },
        onSeekForward = {
            seekHistory.forward(player.positionMs())?.let { target ->
                player.seekTo(target, SeekMode.EXACT)
                sliderPositionMs = target.toFloat()
            }
            canSeekBack = seekHistory.canBack
            canSeekForward = seekHistory.canForward
            interactionCount++
        },
        videoContent = { modifier -> PlayerSurface(player, modifier) },
        onEnterPictureInPicture = pictureInPicture?.enter,
    )
}

@Composable
private fun PlayerSurface(player: NativePlayer, modifier: Modifier) {
    val viewRotation = remember(player) { player.viewRotationDegrees() }
    if (viewRotation != 0) {
        TurnedPlayerSurface(player, viewRotation, modifier)
        return
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        player.setSurface(holder.surface)
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        player.setSurface(null)
                    }
                })
            }
        },
    )
}
