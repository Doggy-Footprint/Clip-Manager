package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme

@Composable
internal fun PlayerPaneLayout(
    uiState: PlayerUiState,
    onToggleControls: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSkip: (deltaMs: Long) -> Unit,
    onSeekChange: (positionMs: Float) -> Unit,
    onSeekFinished: () -> Unit,
    videoContent: @Composable (Modifier) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onStartEdit: (() -> Unit)? = null,
    onToggleFavorite: () -> Unit = {},
    onAddBookmark: (positionMs: Long) -> Unit = {},
    onRemoveBookmark: (id: Long) -> Unit = {},
    onSeekToBookmark: (positionMs: Long) -> Unit = {},
    onSeekBack: () -> Unit = {},
    onSeekForward: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
) {
    var bookmarkSheetVisible by remember { mutableStateOf(false) }
    val backgroundColor = colorResource(R.color.feature_video_player_background)
    val contentColor = colorResource(R.color.feature_video_player_content)

    ClipTheme(darkTheme = true) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onToggleControls() },
            contentAlignment = Alignment.Center,
        ) {
            val paneWidth = maxWidth
            if (uiState.opened) {
                val aspectRatio = uiState.videoAspectRatio
                val videoModifier = if (aspectRatio != null) {
                    Modifier.aspectRatio(
                        aspectRatio,
                        matchHeightConstraintsFirst = matchHeightFirst(maxWidth.value, maxHeight.value, aspectRatio),
                    )
                } else {
                    Modifier.fillMaxSize()
                }
                videoContent(videoModifier)
            } else {
                Text(stringResource(R.string.feature_video_player_open_failed), color = contentColor)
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
                        onAddBookmark = onAddBookmark,
                        onOpenBookmarks = { bookmarkSheetVisible = true },
                        onToggleFavorite = onToggleFavorite,
                        onStartEdit = onStartEdit,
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
                    )
                }
            }
        }
        if (bookmarkSheetVisible) {
            BookmarkSheet(
                bookmarks = uiState.bookmarks,
                onSeek = onSeekToBookmark,
                onRemove = onRemoveBookmark,
                onDismiss = { bookmarkSheetVisible = false },
            )
        }
    }
}

@Composable
internal fun playerIconColors(): IconButtonColors = IconButtonDefaults.iconButtonColors(
    contentColor = colorResource(R.color.feature_video_player_content),
    disabledContentColor = colorResource(R.color.feature_video_player_seek_inactive),
)
