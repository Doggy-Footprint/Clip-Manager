package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.designsystem.theme.color
import com.doggy.clip_manager.core.ui.ViewerFileActions
import kotlinx.coroutines.delay

@Composable
internal fun PlayerPaneLayout(
    uiState: PlayerUiState,
    onToggleControls: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSkip: (deltaMs: Long) -> Unit,
    onSeekChange: (positionMs: Float) -> Unit,
    onSeekFinished: (positionMs: Long) -> Unit,
    videoContent: @Composable (Modifier) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onStartEdit: (() -> Unit)? = null,
    onToggleFavorite: () -> Unit = {},
    bookmarkActions: BookmarkActions = BookmarkActions(),
    onSeekTo: (positionMs: Long) -> Unit = {},
    onSeekBack: () -> Unit = {},
    onSeekForward: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onRepeatModeChange: (RepeatMode) -> Unit = {},
    onShuffleChange: (Boolean) -> Unit = {},
    abRepeatActions: AbRepeatActions = AbRepeatActions(),
    onAudioTrackChange: (streamIndex: Int) -> Unit = {},
    onSubtitleChange: (SubtitleChoice) -> Unit = {},
    onSubtitleOffsetChange: (offsetMs: Long) -> Unit = {},
    onSubtitleLookChange: (SubtitleLook.() -> SubtitleLook) -> Unit = {},
    onOpenSubtitleFile: () -> Unit = {},
    onAspectModeChange: (AspectMode) -> Unit = {},
    onSpeedChange: (Float) -> Unit = {},
    fileActions: ViewerFileActions? = null,
    fileMenu: FileMenu = FileMenu(),
    onEnterPictureInPicture: (() -> Unit)? = null,
    sheets: PlayerSheets = remember { PlayerSheets() },
) {
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback == null) return@LaunchedEffect
        delay(SEEK_FEEDBACK_MS)
        seekFeedback = null
    }
    val levels = rememberDeviceLevels()
    var swipeSession by remember { mutableStateOf<SwipeSession?>(null) }
    var swipeFeedback by remember { mutableStateOf<SwipeFeedback?>(null) }
    LaunchedEffect(swipeSession, swipeFeedback) {
        if (swipeSession != null || swipeFeedback == null) return@LaunchedEffect
        delay(SEEK_FEEDBACK_MS)
        swipeFeedback = null
    }
    val onSwipe by rememberUpdatedState { intent: SwipeIntent ->
        val session = swipeSession ?: SwipeSession(levels, uiState.positionMs, uiState.durationMs).also { swipeSession = it }
        swipeFeedback = session.apply(intent)
    }
    val onSwipeEnd by rememberUpdatedState {
        (swipeFeedback as? SwipeFeedback.Scrub)?.let { onSeekTo(it.targetMs) }
        swipeSession = null
    }
    val onTap by rememberUpdatedState(onToggleControls)
    val onDoubleTap by rememberUpdatedState { zone: DoubleTapZone ->
        if (uiState.opened) {
            when (zone) {
                DoubleTapZone.BACK -> onSkip(-DOUBLE_TAP_SEEK_MS)
                DoubleTapZone.FORWARD -> onSkip(DOUBLE_TAP_SEEK_MS)
                DoubleTapZone.TOGGLE -> onTogglePlayback()
            }
            if (zone != DoubleTapZone.TOGGLE) seekFeedback = seekFeedback.then(forward = zone == DoubleTapZone.FORWARD)
        }
    }
    KeepScreenOn(enabled = uiState.isPlaying)
    val onLight = uiState.background.isLight()

    ClipTheme(darkTheme = true) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(uiState.background.color())
                .clipToBounds()
                .playerTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap(it) })
                .playerSwipeGestures(enabled = uiState.opened, onSwipe = { onSwipe(it) }, onSwipeEnd = { onSwipeEnd() }),
            contentAlignment = Alignment.Center,
        ) {
            val paneWidth = maxWidth
            val paneHeight = maxHeight
            if (uiState.opened) {
                videoContent(Modifier.videoFrame(uiState.aspectMode, uiState.videoAspectRatio))
            } else {
                val color = if (onLight) R.color.feature_video_player_content_on_light else R.color.feature_video_player_content
                Text(stringResource(R.string.feature_video_player_open_failed), color = colorResource(color))
            }

            uiState.subtitleText?.let { text ->
                SubtitleText(
                    text = text,
                    look = uiState.subtitleLook,
                    placement = uiState.subtitlePlacement(),
                    paneHeight = paneHeight,
                    onLight = onLight,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            if (uiState.pictureInPicture) return@BoxWithConstraints

            seekFeedback?.let { feedback ->
                PlayerBadge(
                    text = seekFeedbackText(feedback),
                    modifier = Modifier
                        .align(if (feedback.forward) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = dimensionResource(R.dimen.feature_video_player_seek_feedback_margin)),
                )
            }

            swipeFeedback?.let { feedback ->
                PlayerBadge(text = swipeFeedbackText(feedback), modifier = Modifier.align(Alignment.Center))
            }

            AnimatedVisibility(
                visible = uiState.controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PlayerTopBar(
                        uiState = uiState,
                        onBack = onBack,
                        onAddBookmark = { bookmarkActions.onAdd(it, "") },
                        onOpenBookmarks = { sheets.bookmarks = true },
                        onToggleFavorite = onToggleFavorite,
                        onStartEdit = onStartEdit,
                        onEnterPictureInPicture = onEnterPictureInPicture,
                        onOpenQuickMenu = { sheets.quickMenu = true },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    PlayerBottomBar(
                        uiState = uiState,
                        paneWidth = paneWidth,
                        isFullscreen = isFullscreen,
                        onSeekChange = onSeekChange,
                        onSeekFinished = onSeekFinished,
                        onSkip = onSkip,
                        onTogglePlayback = onTogglePlayback,
                        onSeekBack = onSeekBack,
                        onSeekForward = onSeekForward,
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onToggleFullscreen = onToggleFullscreen,
                        abRepeatActions = abRepeatActions,
                    )
                }
            }
        }
        if (uiState.pictureInPicture) return@ClipTheme
        if (sheets.bookmarks) {
            BookmarkSheet(
                bookmarks = uiState.bookmarks,
                positionMs = uiState.positionMs,
                actions = bookmarkActions,
                onSeek = onSeekTo,
                onDismiss = { sheets.bookmarks = false },
            )
        }
        if (sheets.quickMenu) {
            QuickMenuSheet(
                uiState = uiState,
                fileActions = fileActions,
                onRepeatModeChange = onRepeatModeChange,
                onAudioTrackChange = onAudioTrackChange,
                onSubtitleChange = onSubtitleChange,
                onSubtitleOffsetChange = onSubtitleOffsetChange,
                onSubtitleLookChange = onSubtitleLookChange,
                onOpenSubtitleFile = onOpenSubtitleFile,
                onAspectModeChange = onAspectModeChange,
                onSpeedChange = onSpeedChange,
                fileMenu = fileMenu,
                onShuffleChange = onShuffleChange,
                onOpenAbRepeat = abRepeatActions.onOpen,
                onDismiss = { sheets.quickMenu = false },
            )
        }
    }
}

private fun PlayerUiState.subtitlePlacement(): SubtitlePlacement = when {
    pictureInPicture -> SubtitlePlacement.PICTURE_IN_PICTURE
    controlsVisible && abRepeat != AbRepeat.Off -> SubtitlePlacement.ABOVE_AB_REPEAT
    controlsVisible -> SubtitlePlacement.ABOVE_CONTROLS
    else -> SubtitlePlacement.BOTTOM
}

@Composable
internal fun playerIconColors(): IconButtonColors = IconButtonDefaults.iconButtonColors(
    contentColor = colorResource(R.color.feature_video_player_content),
    disabledContentColor = colorResource(R.color.feature_video_player_seek_inactive),
)
