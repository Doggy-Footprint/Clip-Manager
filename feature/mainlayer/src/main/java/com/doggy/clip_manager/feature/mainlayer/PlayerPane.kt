package com.doggy.clip_manager.feature.mainlayer

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.SeekMode
import com.doggy.clip_manager.core.player.ScrubThrottle
import com.doggy.clip_manager.core.player.SeekHistory
import com.doggy.clip_manager.core.ui.SizeBadge
import com.doggy.clip_manager.core.ui.ViewerTopBar
import com.doggy.clip_manager.core.ui.formatTime
import kotlinx.coroutines.delay
import java.io.File

private const val CONTROLS_AUTO_HIDE_MS = 5_000L
private const val SKIP_STEP_MS = 5_000L
private const val CONTROL_BUTTON_COUNT = 7

@Composable
fun PlayerPane(
    path: String?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    onStartEdit: ((durationUs: Long) -> Unit)? = null,
    sizeBytes: Long? = null,
    viewModel: PlayerViewModel = hiltViewModel(),
    metadataViewModel: MediaMetadataViewModel = hiltViewModel(),
) {
    if (path == null) {
        EmptyState(
            icon = ClipIcons.Video,
            title = stringResource(R.string.feature_mainlayer_empty_title),
            modifier = modifier,
        )
        return
    }
    LaunchedEffect(path) {
        viewModel.open(path)
        metadataViewModel.bind(path, MediaKind.VIDEO)
    }
    val currentPath = viewModel.path ?: return
    key(currentPath) {
        Box(modifier) { PlayerContent(viewModel, metadataViewModel, sizeBytes, isFullscreen, onToggleFullscreen, onStartEdit) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerContent(
    viewModel: PlayerViewModel,
    metadataViewModel: MediaMetadataViewModel,
    sizeBytes: Long?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onStartEdit: ((durationUs: Long) -> Unit)?,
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

    // The pane is swapped out wholesale when editing starts; without this the released surface
    // would leave playback running with audio only.
    DisposableEffect(player) { onDispose { player.pause() } }

    var sliderPositionMs by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(player.isPlaying()) }
    var wasPlayingBeforeDrag by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(isDragging) {
        while (!isDragging) {
            sliderPositionMs = player.positionMs().toFloat()
            isPlaying = player.isPlaying()
            delay(200)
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
    )

    PlayerPaneLayout(
        uiState = uiState,
        onToggleControls = { controlsVisible = !controlsVisible },
        onTogglePlayback = {
            if (player.isPlaying()) player.pause() else player.play()
            isPlaying = player.isPlaying()
            interactionCount++
        },
        onSkip = { deltaMs ->
            val target = skipTargetMs(player.positionMs(), deltaMs, durationMs)
            player.seekTo(target, SeekMode.KEYFRAME)
            sliderPositionMs = target.toFloat()
            interactionCount++
        },
        onSeekChange = { positionMs ->
            if (!isDragging) {
                isDragging = true
                gestureRecorder.onGestureStart(player.positionMs())
                wasPlayingBeforeDrag = player.isPlaying()
                player.pause()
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
        onStartEdit = onStartEdit?.let { start -> { start(durationMs * 1_000L) } },
        onSeekFinished = {
            scrubThrottle.onDragEnd()
            isDragging = false
            gestureRecorder.onFinished()
            canSeekBack = seekHistory.canBack
            canSeekForward = seekHistory.canForward
            if (wasPlayingBeforeDrag) player.play()
            interactionCount++
        },
        onToggleFavorite = metadataViewModel::toggleFavorite,
        onAddBookmark = metadataViewModel::addBookmark,
        onRemoveBookmark = metadataViewModel::removeBookmark,
        onSeekToBookmark = { positionMs ->
            val target = positionMs.coerceIn(0L, maxOf(durationMs, 0L))
            player.seekTo(target, SeekMode.KEYFRAME)
            sliderPositionMs = target.toFloat()
            interactionCount++
        },
        onSeekBack = {
            seekHistory.back(player.positionMs())?.let { target ->
                player.seekTo(target, SeekMode.KEYFRAME)
                sliderPositionMs = target.toFloat()
            }
            canSeekBack = seekHistory.canBack
            canSeekForward = seekHistory.canForward
            interactionCount++
        },
        onSeekForward = {
            seekHistory.forward(player.positionMs())?.let { target ->
                player.seekTo(target, SeekMode.KEYFRAME)
                sliderPositionMs = target.toFloat()
            }
            canSeekBack = seekHistory.canBack
            canSeekForward = seekHistory.canForward
            interactionCount++
        },
        videoContent = { modifier ->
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
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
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
) {
    var bookmarkSheetVisible by remember { mutableStateOf(false) }
    val markerColor = colorResource(R.color.feature_mainlayer_bookmark_marker)
    val favoriteColor = colorResource(R.color.feature_mainlayer_favorite)
    val backgroundColor = colorResource(R.color.feature_mainlayer_background)
    val contentColor = colorResource(R.color.feature_mainlayer_content)
    val scrimColor = colorResource(R.color.feature_mainlayer_scrim)
    val seekInactiveColor = colorResource(R.color.feature_mainlayer_seek_inactive)
    val iconColors = IconButtonDefaults.iconButtonColors(
        contentColor = contentColor,
        disabledContentColor = seekInactiveColor,
    )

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
            val controlSpacingRatio = ResourcesCompat.getFloat(
                LocalContext.current.resources,
                R.dimen.feature_mainlayer_control_spacing_ratio,
            )
            val paneWidth = maxWidth
            val controlSpacing = paneWidth * controlSpacingRatio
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
                Text(stringResource(R.string.feature_mainlayer_open_failed), color = contentColor)
            }

            AnimatedVisibility(
                visible = uiState.controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    ViewerTopBar(
                        title = uiState.title,
                        contentColor = contentColor,
                        badges = {
                            uiState.sizeBytes?.let { SizeBadge(bytes = it, contentColor = contentColor) }
                        },
                        actions = {
                            BookmarkButton(
                                enabled = uiState.metadataEnabled,
                                color = if (uiState.metadataEnabled) contentColor else seekInactiveColor,
                                onClick = { onAddBookmark(uiState.positionMs) },
                                onLongClick = { bookmarkSheetVisible = true },
                            )
                            IconButton(
                                onClick = onToggleFavorite,
                                enabled = uiState.metadataEnabled,
                                colors = iconColors,
                                modifier = Modifier.semantics { selected = uiState.isFavorite },
                            ) {
                                Icon(
                                    imageVector = if (uiState.isFavorite) ClipIcons.Favorite else ClipIcons.FavoriteBorder,
                                    contentDescription = stringResource(R.string.feature_mainlayer_favorite),
                                    tint = if (uiState.isFavorite) favoriteColor else LocalContentColor.current,
                                )
                            }
                            if (onStartEdit != null) {
                                IconButton(onClick = onStartEdit, enabled = uiState.opened, colors = iconColors) {
                                    Icon(ClipIcons.Edit, stringResource(R.string.feature_mainlayer_edit))
                                }
                            }
                            IconButton(onClick = {}, colors = iconColors) {
                                Icon(ClipIcons.MoreVert, stringResource(R.string.feature_mainlayer_quick_menu))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(scrimColor, Color.Transparent)))
                            .padding(
                                horizontal = dimensionResource(R.dimen.feature_mainlayer_overlay_padding_horizontal),
                                vertical = dimensionResource(R.dimen.feature_mainlayer_overlay_padding_vertical),
                            ),
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, scrimColor)))
                            .padding(
                                horizontal = dimensionResource(R.dimen.feature_mainlayer_overlay_padding_horizontal),
                                vertical = dimensionResource(R.dimen.feature_mainlayer_overlay_padding_vertical),
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = formatTime(uiState.positionMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor,
                            )
                            Spacer(Modifier.width(dimensionResource(R.dimen.feature_mainlayer_seek_time_spacing)))
                            val valueMax = if (uiState.durationMs > 0) uiState.durationMs.toFloat() else 1f
                            val thumbSize = dimensionResource(R.dimen.feature_mainlayer_seek_thumb_size)
                            val trackHeight = dimensionResource(R.dimen.feature_mainlayer_seek_track_height)
                            val markerWidth = dimensionResource(R.dimen.feature_mainlayer_bookmark_marker_width)
                            val markerHeight = dimensionResource(R.dimen.feature_mainlayer_bookmark_marker_height)
                            Slider(
                                value = uiState.positionMs.toFloat(),
                                valueRange = 0f..valueMax,
                                enabled = uiState.opened,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                // The Slider's thumb slot is not vertically centered against a custom
                                // track, so the knob is drawn from the track and the slot only reserves width.
                                thumb = { Spacer(Modifier.size(thumbSize)) },
                                track = {
                                    val fraction = (uiState.positionMs / valueMax).coerceIn(0f, 1f)
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(maxOf(trackHeight, markerHeight)),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxWidth().height(trackHeight)) {
                                            val centerY = size.height / 2
                                            val filledX = size.width * fraction
                                            drawLine(seekInactiveColor, Offset(0f, centerY), Offset(size.width, centerY), size.height)
                                            drawLine(contentColor, Offset(0f, centerY), Offset(filledX, centerY), size.height)
                                            drawCircle(contentColor, thumbSize.toPx() / 2, Offset(filledX, centerY))
                                        }
                                        uiState.bookmarks.forEach { bookmark ->
                                            val markerFraction = (bookmark.position / valueMax).coerceIn(0f, 1f)
                                            Box(
                                                Modifier
                                                    .offset(x = maxWidth * markerFraction - markerWidth / 2)
                                                    .size(markerWidth, markerHeight)
                                                    .background(markerColor)
                                                    .testTag("bookmarkMarker"),
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(dimensionResource(R.dimen.feature_mainlayer_seek_time_spacing)))
                            Text(
                                text = formatTime(uiState.durationMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor,
                            )
                        }
                        val buttonSize = dimensionResource(R.dimen.feature_mainlayer_control_button_size)
                        val iconSize = dimensionResource(R.dimen.feature_mainlayer_control_icon_size)
                        val fullscreenSize = dimensionResource(R.dimen.feature_mainlayer_action_button_size)
                        val rowWidth = paneWidth - dimensionResource(R.dimen.feature_mainlayer_overlay_padding_horizontal) * 2
                        // Seven buttons plus the fullscreen button only fit side by side on wide panes; on narrow
                        // ones the buttons shrink to share the row with the fullscreen button instead of overlapping it.
                        val fitsCentered = rowWidth >= buttonSize * CONTROL_BUTTON_COUNT +
                            controlSpacing * (CONTROL_BUTTON_COUNT - 1) + fullscreenSize * 2
                        // Whole-pixel sizes: fractional per-button widths round at placement and can overlap by 1px.
                        val density = LocalDensity.current
                        fun Dp.floorToPx(): Dp = with(density) { toPx().toInt().toDp() }
                        val shrunkSize = minOf(buttonSize, (rowWidth - fullscreenSize) / CONTROL_BUTTON_COUNT).floorToPx()
                        val shrunkSpacing = ((rowWidth - fullscreenSize - shrunkSize * CONTROL_BUTTON_COUNT) /
                            (CONTROL_BUTTON_COUNT - 1)).coerceIn(0.dp, controlSpacing).floorToPx()
                        val controls: @Composable (Dp, Dp) -> Unit = { size, icon ->
                            PlayerControlButton(ClipIcons.SkipPrevious, R.string.feature_mainlayer_previous, false, iconColors, size, icon) {}
                            PlayerControlButton(ClipIcons.Replay5, R.string.feature_mainlayer_rewind, uiState.opened, iconColors, size, icon) {
                                onSkip(-SKIP_STEP_MS)
                            }
                            PlayerControlButton(
                                icon = if (uiState.isPlaying) ClipIcons.Pause else ClipIcons.Play,
                                description = if (uiState.isPlaying) R.string.feature_mainlayer_pause else R.string.feature_mainlayer_play,
                                enabled = uiState.opened,
                                colors = iconColors,
                                buttonSize = size,
                                iconSize = icon,
                                onClick = onTogglePlayback,
                            )
                            PlayerControlButton(ClipIcons.Forward5, R.string.feature_mainlayer_forward, uiState.opened, iconColors, size, icon) {
                                onSkip(SKIP_STEP_MS)
                            }
                            PlayerControlButton(ClipIcons.SkipNext, R.string.feature_mainlayer_next, false, iconColors, size, icon) {}
                            PlayerControlButton(
                                ClipIcons.HistoryBack, R.string.feature_mainlayer_history_back, uiState.canSeekBack, iconColors,
                                size, icon, onSeekBack,
                            )
                            PlayerControlButton(
                                ClipIcons.HistoryForward, R.string.feature_mainlayer_history_forward, uiState.canSeekForward,
                                iconColors, size, icon, onSeekForward,
                            )
                        }
                        val fullscreenButton: @Composable (Modifier) -> Unit = { modifier ->
                            IconButton(onClick = onToggleFullscreen, colors = iconColors, modifier = modifier.size(fullscreenSize)) {
                                Icon(
                                    imageVector = if (isFullscreen) ClipIcons.FullscreenExit else ClipIcons.Fullscreen,
                                    contentDescription = stringResource(
                                        if (isFullscreen) R.string.feature_mainlayer_exit_fullscreen else R.string.feature_mainlayer_fullscreen,
                                    ),
                                )
                            }
                        }
                        if (fitsCentered) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(controlSpacing, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { controls(buttonSize, iconSize) }
                                fullscreenButton(Modifier.align(Alignment.CenterEnd))
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(shrunkSpacing, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f),
                                ) { controls(shrunkSize, (iconSize * (shrunkSize / buttonSize)).floorToPx()) }
                                fullscreenButton(Modifier)
                            }
                        }
                    }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookmarkButton(
    enabled: Boolean,
    color: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(dimensionResource(R.dimen.feature_mainlayer_action_button_size))
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(R.string.feature_mainlayer_bookmark_add),
                onLongClickLabel = stringResource(R.string.feature_mainlayer_bookmark_open_list),
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Icon(
            imageVector = ClipIcons.Bookmark,
            contentDescription = stringResource(R.string.feature_mainlayer_bookmark_add),
            tint = color,
            modifier = Modifier.size(dimensionResource(R.dimen.feature_mainlayer_action_icon_size)),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarkSheet(
    bookmarks: List<Bookmark>,
    onSeek: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val itemPadding = dimensionResource(R.dimen.feature_mainlayer_bookmark_sheet_item_padding)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.feature_mainlayer_bookmark_list_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = itemPadding),
        )
        if (bookmarks.isEmpty()) {
            Text(
                text = stringResource(R.string.feature_mainlayer_bookmark_empty),
                modifier = Modifier.padding(itemPadding),
            )
        }
        LazyColumn {
            items(bookmarks, key = { it.id }) { bookmark ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSeek(bookmark.position)
                            onDismiss()
                        }
                        .padding(start = itemPadding),
                ) {
                    Text(text = formatTime(bookmark.position), modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemove(bookmark.id) }) {
                        Icon(ClipIcons.Trash, stringResource(R.string.feature_mainlayer_bookmark_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControlButton(
    icon: ImageVector,
    @StringRes description: Int,
    enabled: Boolean,
    colors: IconButtonColors,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = Modifier.size(buttonSize),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(description),
            modifier = Modifier.size(iconSize),
        )
    }
}
