package com.doggy.clip_manager.feature.media_grid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

@Composable
internal fun MediaGridRoute(
    kind: MediaKind,
    modifier: Modifier = Modifier,
    navigator: ExtensionNavigator = LocalExtensionNavigator.current,
    viewModel: MediaGridViewModel = hiltViewModel(),
    operations: OperationViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val uiState by viewModel.uiState(kind).collectAsStateWithLifecycle()
    val filter by viewModel.filter(kind).collectAsStateWithLifecycle()
    val selectedUri by viewModel.selectedUri.collectAsStateWithLifecycle()
    val refreshTick by operations.refreshTick.collectAsStateWithLifecycle()
    val message by operations.message.collectAsStateWithLifecycle()
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()
    val cards = (uiState as? MediaGridUiState.Success)?.cards.orEmpty()
    val sections = (uiState as? MediaGridUiState.Success)?.sections.orEmpty()
    val favoriteFailed = stringResource(R.string.feature_media_grid_favorite_failed)

    BackHandler(enabled = filter.search != null && navigator.openState.current == null) {
        viewModel.changeFilter(kind) { it.copy(search = null) }
    }
    BackHandler(enabled = selectionMode && navigator.openState.overlay == null) { operations.clearSelection() }

    LaunchedEffect(permission.granted) {
        if (permission.granted) viewModel.reload()
    }
    LaunchedEffect(refreshTick) {
        if (refreshTick > 0) viewModel.reload()
    }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        operations.consumeMessage()
    }
    val openKeys = navigator.openState.keys()
    val openFiles = remember(cards, openKeys) {
        val listed = cards.flatMap { it.files }
        openKeys.mapNotNull { key -> listed.firstOrNull { it.isAt(key) } }
    }
    val openFile = openFiles.firstOrNull()
    LaunchedEffect(openFile?.key) {
        openFile?.let { viewModel.rememberOpened(kind, it) }
    }
    ScrollToLastOpenedOnce(gridState, cards, sections) { openFile?.key ?: viewModel.lastOpened(kind) }

    val highlighted = openFiles.map { it.entry.uri }.ifEmpty { listOfNotNull(selectedUri) }.toSet()
    KeepInViewWhenTheWidthChanges(gridState, sections) { cards.indexOfFirst { card -> card.files.any { it.entry.uri in highlighted } } }

    Box(modifier.fillMaxSize()) {
        MediaGridScreen(
            kind = kind,
            uiState = uiState,
            permissionGranted = permission.granted,
            onRequestPermission = permission::request,
            onOpen = { card ->
                viewModel.rememberOpened(kind, card.files.first())
                navigator.open(card.entry.openRequest(), cards.flatMap { it.queue() })
            },
            modifier = Modifier.fillMaxSize(),
            openUris = highlighted,
            viewerOpen = navigator.openState.current != null,
            operations = operations,
            filter = filter,
            events = GridEvents(
                onFilter = { change -> viewModel.changeFilter(kind, change) },
                onSort = { viewModel.chooseSort(kind, it) },
                onLayout = { viewModel.chooseLayout(kind, it) },
                onHideResumable = { viewModel.hideResumable(kind, it) },
                onFavorite = { card -> viewModel.toggleFavorite(card) { operations.filesChanged(favoriteFailed) } },
            ),
            gridState = gridState,
        )
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ScrollToLastOpenedOnce(gridState: LazyGridState, cards: List<MediaCard>, sections: List<CardSection>, lastOpened: suspend () -> String?) {
    var arrived by rememberSaveable { mutableStateOf(false) }
    val shown by rememberUpdatedState(cards)
    val shownSections by rememberUpdatedState(sections)
    LaunchedEffect(Unit) {
        if (arrived) return@LaunchedEffect
        snapshotFlow { shown.isNotEmpty() }.first { it }
        arrived = true
        val key = lastOpened() ?: return@LaunchedEffect
        val index = shown.indexOfFirst { card -> card.files.any { it.isAt(key) } }
        if (index >= 0) gridState.bringIntoView(shownSections.itemOf(index))
    }
}

@Composable
private fun KeepInViewWhenTheWidthChanges(gridState: LazyGridState, sections: List<CardSection>, indexOf: () -> Int) {
    val index by rememberUpdatedState(indexOf)
    val shownSections by rememberUpdatedState(sections)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.viewportSize.width }.filter { it > 0 }.drop(1).collect {
            withFrameNanos {}
            val shown = index()
            if (shown >= 0) gridState.bringIntoView(shownSections.itemOf(shown))
        }
    }
}

private suspend fun LazyGridState.bringIntoView(index: Int) {
    val layout = snapshotFlow { layoutInfo }.first { it.totalItemsCount > index }
    val alreadyShown = layout.visibleItemsInfo.any {
        it.index == index && it.offset.y >= layout.viewportStartOffset && it.offset.y + it.size.height <= layout.viewportEndOffset
    }
    if (!alreadyShown) scrollToItem(index)
}

private fun OpenState.keys(): List<String> = listOfNotNull(overlay, videoSlot?.request).mapNotNull { request ->
    when (request) {
        is OpenRequest.Video -> request.path
        is OpenRequest.Image -> request.uri
        is OpenRequest.File -> when (val source = request.source) {
            is FileOperationSource.Local -> source.file.path
            is FileOperationSource.Content -> source.uri
            is FileOperationSource.Archived -> null
        }
    }
}

internal fun MediaEntry.openRequest(): OpenRequest = opensAs?.let { OpenRequest.File(toSource(), it) } ?: when (kind) {
    MediaKind.IMAGE -> OpenRequest.Image(uri)
    MediaKind.AUDIO -> OpenRequest.File(toSource())
    MediaKind.VIDEO -> filePath?.let(OpenRequest::Video) ?: OpenRequest.File(toSource())
}

internal fun MediaCard.queue(): List<OpenRequest> = when (kind) {
    MediaKind.VIDEO -> listOf(entry.openRequest())
    MediaKind.AUDIO, MediaKind.IMAGE -> files.map { it.entry.openRequest() }
}
