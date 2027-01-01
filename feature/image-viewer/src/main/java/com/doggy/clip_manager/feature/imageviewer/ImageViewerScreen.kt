package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.data.operation.userMessageOf
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.designsystem.theme.color
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.ViewerState

private const val LIGHT_LUMINANCE = 0.5f
private const val QUARTERS_PER_TURN = 4

@Composable
internal fun ImageViewerScreen(
    viewModel: PhotoViewModel,
    sources: SourceReader,
    editor: FileInfoEditor?,
    request: OpenRequest.Overlay,
    onFilesChanged: (message: String) -> Unit,
    modifier: Modifier,
) {
    val navigator = LocalExtensionNavigator.current
    val resolver = LocalContext.current.contentResolver
    val shown = remember(resolver) { ShownImages(resolver, sources) }
    val queue = remember(request, navigator.openState) { navigator.queueAround(request) }
    val latest by remember(viewModel, request) { viewModel.photo(request) }.collectAsStateWithLifecycle(null)
    val onScreen = latest?.takeIf { it.request == request }?.stored
    val background by viewModel.background.collectAsStateWithLifecycle()
    var infoShown by remember { mutableStateOf(false) }
    var editing by rememberSaveable(request) { mutableStateOf(false) }
    var turns by rememberSaveable(request) { mutableIntStateOf(0) }
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val timesSaved = remember { mutableStateMapOf<OpenRequest.Overlay, Int>() }
    val turnSaved = stringResource(R.string.feature_image_viewer_turn_saved)
    val turnNotSaved = stringResource(R.string.feature_image_viewer_turn_not_saved)
    fun saveTurn(photo: StoredPhoto) {
        val saved = turns
        viewModel.saveTurn(request, photo, saved) { result ->
            when (result) {
                is TurnResult.Saved -> {
                    timesSaved[request] = (timesSaved[request] ?: 0) + 1
                    turns -= saved
                    navigator.replaceOverlay(request, result.request)
                    onFilesChanged(turnSaved)
                }
                is TurnResult.Failed -> onFilesChanged(userMessageOf(result.cause, fallback = turnNotSaved))
            }
        }
    }
    var slideshow by rememberSaveable { mutableStateOf(false) }
    val stopSlideshow = { slideshow = false }
    val actions = @Composable {
        latest?.stored?.let { stored ->
            FavoriteToggle(stored.info.favorite, enabled = onScreen != null && !saving, onToggle = { onScreen?.let(viewModel::toggleFavorite) })
            if (editor != null) {
                IconButton(onClick = { editing = true }, enabled = onScreen != null) {
                    Icon(ClipIcons.TagOutlined, contentDescription = stringResource(R.string.feature_image_viewer_edit_file_info))
                }
            }
        }
        IconButton(onClick = { turns++ }) {
            Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = stringResource(R.string.feature_image_viewer_rotate))
        }
        if (queue.pages.size > 1) {
            IconButton(
                onClick = {
                    if (queue.index == queue.pages.lastIndex) navigator.openAdjacent(request, -queue.index)
                    slideshow = true
                },
            ) {
                Icon(Icons.Outlined.Slideshow, contentDescription = stringResource(R.string.feature_image_viewer_slideshow))
            }
        }
        IconButton(onClick = { infoShown = true }) {
            Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.feature_image_viewer_info))
        }
    }
    val pictures = rememberMovable {
        ImagePager(
            queue,
            onSettled = { page -> navigator.openAdjacent(request, page - queue.index) },
            slideshow = slideshow,
            onSlideshowEnd = stopSlideshow,
        ) { page, isCurrent ->
            ImagePage(shown, page, timesSaved[page] ?: 0, isCurrent, turns = if (page == request) turns else 0)
        }
    }
    val backgroundColor = background.color()
    Surface(modifier, color = backgroundColor, contentColor = contentColorOn(backgroundColor)) {
        BoxWithConstraints {
            val besideTitle = maxWidth >= dimensionResource(R.dimen.feature_image_viewer_actions_beside_title_min_width)
            ViewerFrame(
                ViewerState.Ready(queue),
                onClose = if (slideshow) stopSlideshow else navigator::closeOverlay,
                title = latest?.title.orEmpty(),
                immersive = slideshow,
                actions = { if (besideTitle) actions() },
            ) {
                Column {
                    Box(Modifier.weight(1f)) {
                        pictures()
                        if (!slideshow && onScreen?.canKeepATurn == true && turns % QUARTERS_PER_TURN != 0) {
                            SaveTurnButton(enabled = !saving, onClick = { saveTurn(onScreen) }, Modifier.align(Alignment.BottomCenter))
                        }
                        if (slideshow) SlideshowCover(onStop = stopSlideshow)
                    }
                    if (!besideTitle && !slideshow) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { actions() }
                }
            }
        }
    }
    if (infoShown) ImageInfoDialog(shown, request, onDismiss = { infoShown = false })
    if (editing && editor != null && onScreen != null) editor.Content(onScreen.path, MediaKind.IMAGE, onDismiss = { editing = false })
}

@Composable
private fun rememberMovable(content: @Composable () -> Unit): @Composable () -> Unit {
    val latest by rememberUpdatedState(content)
    return remember { movableContentOf { latest() } }
}

@Composable
private fun FavoriteToggle(favorite: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    IconToggleButton(
        checked = favorite,
        onCheckedChange = { onToggle() },
        enabled = enabled,
        colors = IconButtonDefaults.iconToggleButtonColors(checkedContentColor = LocalContentColor.current),
    ) {
        Icon(
            if (favorite) ClipIcons.Favorite else ClipIcons.FavoriteBorder,
            contentDescription = stringResource(R.string.feature_image_viewer_favorite),
        )
    }
}

@Composable
private fun SaveTurnButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    FilledTonalButton(onClick, modifier.padding(dimensionResource(R.dimen.feature_image_viewer_save_turn_margin)), enabled) {
        Icon(Icons.Outlined.Save, contentDescription = null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize))
        Text(stringResource(R.string.feature_image_viewer_save_turn))
    }
}

@Composable
private fun contentColorOn(background: Color): Color = colorResource(
    if (background.luminance() > LIGHT_LUMINANCE) R.color.feature_image_viewer_content_on_light else R.color.feature_image_viewer_content_on_dark,
)
