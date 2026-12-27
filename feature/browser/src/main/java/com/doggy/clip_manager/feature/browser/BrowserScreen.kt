package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.suggestZipName
import com.doggy.clip_manager.core.designsystem.component.ClipTopAppBar
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.operation.SelectionBottomBar
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.operation.TransferBar
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.RoomyGridCells
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import java.io.File
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

internal fun isArchiveName(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".zip") || lower.endsWith(".cbz") || lower.endsWith(".7z") ||
        lower.endsWith(".tar") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar.xz")
}

@Composable
internal fun BrowserScreen(
    uiState: BrowserUiState,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onEntryClick: (FileEntry) -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    playingPath: String? = null,
    opened: FileOperationSource? = null,
    compact: Boolean = false,
    operations: OperationViewModel? = null,
    onOpenAsFolder: (FileEntry) -> Unit = {},
    thumbnailLoader: ThumbnailLoader = LocalThumbnailLoader.current,
    onOptionsChange: ((ListingOptions) -> Unit)? = null,
    onLayoutChange: ((EntryLayout) -> Unit)? = null,
    reveal: Set<String> = emptySet(),
    onRevealed: () -> Unit = {},
    search: FolderSearch? = null,
    onSearchChange: ((String?) -> Unit)? = null,
    onPlaceClick: (Place) -> Unit = {},
    scrollMemory: ScrollMemory = remember { ScrollMemory() },
    nameRequests: MutableState<NameRequest?> = remember { mutableStateOf(null) },
    favorites: FavoriteControls? = null,
    spaces: Map<File, StorageSpace>? = null,
    onOpenComic: (ArchiveLocation) -> Unit = {},
) {
    val success = uiState as? BrowserUiState.Success
    val readOnly = success?.archive?.readOnly == true
    val shown = search?.results ?: success?.entries.orEmpty()
    val internalLabel = stringResource(R.string.feature_browser_storage_root)

    val place = listOf(success?.currentDir?.path, success?.archive?.path, search?.query).toString()
    var selectionPlace by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(place) {
        if (selectionPlace != place) operations?.leaveScreen()
        selectionPlace = place
    }

    val selectionMode = operations?.selectionMode?.collectAsStateWithLifecycle()?.value ?: false
    val selected = operations?.selected?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val staged = operations?.staged?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val stagedMove = operations?.stagedMove?.collectAsStateWithLifecycle()?.value ?: false
    val conflict = operations?.conflict?.collectAsStateWithLifecycle()?.value
    var applyRemaining by remember { mutableStateOf(false) }
    var nameRequest by nameRequests

    fun sourceOf(entry: FileEntry): FileOperationSource = operationSource(entry, success?.archive)

    val handoff = rememberFileHandoff()
    val scope = rememberCoroutineScope()

    fun zipRequest(sources: List<FileOperationSource>, parent: File): NameRequest? =
        success?.let { NameRequest.Zip(sources, parent, suggestZipName(it.zipBase(sources, shown, internalLabel), parent)) }

    fun actionsOf(entry: FileEntry): EntryActions {
        val source = sourceOf(entry)
        val local = success?.archive == null
        val file = !entry.isDirectory
        val zipFolder = if (local) entry.file.parentFile else success?.currentDir
        return EntryActions(
            source = source,
            readOnly = readOnly,
            selected = operations != null && selected.contains(source),
            playing = entry.file.absolutePath == playingPath,
            selecting = selectionMode,
            onClick = { if (operations != null && selectionMode) operations.toggle(source) else onEntryClick(entry) },
            onLongClick = { operations?.beginSelection(source) },
            onOpenAsFolder = if (local && isArchiveName(entry.file.name)) { { onOpenAsFolder(entry) } } else null,
            onRename = if (local) { { nameRequest = NameRequest.Rename(entry) } } else null,
            onZip = zipFolder?.let { dir -> { nameRequest = zipRequest(listOf(source), dir) } },
            favorite = if (local) favorites?.of(entry) else null,
            onOpenWith = if (file) { { scope.launch { handoff.openWith(source) } } } else null,
            onShare = if (file) { { scope.launch { handoff.share(listOf(source)) } } } else null,
        )
    }

    val storageHeader: (@Composable () -> Unit)? = if (spaces != null && success?.isAtRoot == true && search == null && !compact) {
        {
            StorageSpaces(
                volumes = listOf(StorageVolume(internalLabel, success.root)) + success.volumes,
                spaces = spaces,
                modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.feature_browser_space_card_inset)),
            )
        }
    } else {
        null
    }
    val location = success?.location
    val arrangement = success?.options ?: ListingOptions()
    val folderState = remember(location, arrangement) {
        val start = location?.let { scrollMemory.startOf(it, arrangement) } ?: ListPosition()
        LazyGridState(start.index, start.offset)
    }
    LaunchedEffect(location, arrangement, folderState) {
        if (location == null) return@LaunchedEffect
        snapshotFlow { ListPosition(folderState.firstVisibleItemIndex, folderState.firstVisibleItemScrollOffset) }
            .collect { scrollMemory.keep(location, arrangement, it) }
    }
    val resultState = rememberLazyGridState()
    LaunchedEffect(reveal, success?.entries, folderState) {
        val entries = success?.entries.orEmpty()
        val index = entries.indexOfFirst { it.file.absolutePath in reveal }
        if (index < 0) return@LaunchedEffect
        withFrameNanos {}
        if (!folderState.fullyShows(entries[index].file.absolutePath)) folderState.animateScrollToItem(if (storageHeader == null) index else index + 1)
        onRevealed()
    }
    val shownState = if (search == null) folderState else resultState
    val openedRow by rememberUpdatedState {
        val index = if (opened == null) -1 else shown.indexOfFirst { sourceOf(it) == opened }
        if (index < 0) null else shown[index].file.absolutePath to if (storageHeader == null) index else index + 1
    }
    LaunchedEffect(shownState) {
        snapshotFlow { shownState.layoutInfo.viewportSize.width }.filter { it > 0 }.drop(1).collect {
            withFrameNanos {}
            val (key, index) = openedRow() ?: return@collect
            if (!shownState.fullyShows(key)) shownState.scrollToItem(index)
        }
    }

    val listPadding = dimensionResource(R.dimen.feature_browser_list_padding)
    val listGap = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_list_gap))

    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onOptionsChange != null && success != null && permissionGranted && !compact && !selectionMode) {
                BrowserActions(
                    options = success.options,
                    onOptionsChange = onOptionsChange,
                    onNewFolder = if (operations != null && success.archive == null) {
                        { nameRequest = NameRequest.NewFolder(success.currentDir) }
                    } else {
                        null
                    },
                    onSearch = if (onSearchChange != null && success.archive == null && search == null) {
                        { onSearchChange("") }
                    } else {
                        null
                    },
                    layout = success.layout,
                    onLayoutChange = onLayoutChange,
                    favorite = if (success.archive == null && !success.isAtRoot) favorites?.of(success.currentDir, kind = null) else null,
                    onOpenComic = success.archive?.takeIf { it.picturesOnly }?.let { archive -> { onOpenComic(archive) } },
                )
            }
            if (operations != null) {
                SelectionTopBar(
                    selectionMode = selectionMode,
                    count = selected.size,
                    onSelect = { operations.enterSelection() },
                    onExit = { operations.clearSelection() },
                    modifier = Modifier.weight(1f),
                    onSelectAll = success?.let { { operations.selectAll(shown.map(::sourceOf)) } },
                )
            }
        }
        if (search != null && onSearchChange != null) {
            SearchField(search.query, onQueryChange = onSearchChange, onClose = { onSearchChange(null) }, compact = compact)
        } else if (compact) {
            if (permissionGranted && success != null && !success.isAtRoot) {
                IconButton(onClick = onNavigateUp, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(ClipIcons.ArrowBack, contentDescription = null)
                }
            }
        } else {
            ClipTopAppBar(
                title = success?.archive?.let { archive ->
                    if (archive.path.isEmpty()) archive.source.name else "${archive.source.name}/${archive.path}"
                } ?: success?.takeUnless { it.isAtRoot }?.currentDir?.name
                    ?: stringResource(R.string.feature_browser_title),
                onNavigateUp = if (permissionGranted && success != null && !success.isAtRoot) onNavigateUp else null,
            )
            if (permissionGranted && success != null) Breadcrumbs(success.crumbs(internalLabel), onCrumbClick = onPlaceClick)
            val storages = success?.takeIf { it.volumes.isNotEmpty() }?.let { Storages(StorageVolume(internalLabel, it.root), it.volumes, it.volumeRoot) }
            val pinned = favorites?.folders.orEmpty()
            if (permissionGranted && (storages != null || pinned.isNotEmpty())) {
                PlacesBar(
                    storages = storages,
                    favorites = pinned,
                    current = success?.location,
                    onOpen = { onPlaceClick(Place.Folder(it)) },
                    onForget = { favorites?.onChange?.invoke(it, null, false) },
                )
            }
        }
        if (search?.complete == false) LinearProgressIndicator(Modifier.fillMaxWidth())
        Box(Modifier.weight(1f)) {
            when {
                compact && (!permissionGranted || success == null || shown.isEmpty()) -> Unit
                !permissionGranted -> EmptyState(
                    icon = ClipIcons.Lock,
                    title = stringResource(R.string.feature_browser_permission_title),
                    body = stringResource(R.string.feature_browser_permission_body),
                    actionLabel = stringResource(R.string.feature_browser_permission_action),
                    onAction = onRequestPermission,
                )
                success == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                search != null && shown.isEmpty() -> if (search.complete && search.query.isNotBlank()) {
                    EmptyState(icon = Icons.Rounded.SearchOff, title = stringResource(R.string.feature_browser_search_empty))
                }
                shown.isEmpty() -> Column(Modifier.padding(listPadding)) {
                    storageHeader?.invoke()
                    EmptyState(icon = ClipIcons.FolderOpen, title = stringResource(R.string.feature_browser_empty_title))
                }
                else -> {
                    val grid = !compact && success.layout == EntryLayout.GRID
                    LazyVerticalGrid(
                        columns = when {
                            compact -> GridCells.Fixed(1)
                            grid -> RoomyGridCells(dimensionResource(R.dimen.feature_browser_grid_cell_min_width))
                            else -> GridCells.Adaptive(dimensionResource(R.dimen.feature_browser_row_min_width))
                        },
                        modifier = Modifier.fillMaxSize(),
                        state = shownState,
                        contentPadding = PaddingValues(listPadding),
                        verticalArrangement = listGap,
                        horizontalArrangement = listGap,
                    ) {
                        if (storageHeader != null) item(key = STORAGE_HEADER_KEY, span = { GridItemSpan(maxLineSpan) }) { storageHeader() }
                        items(shown, key = { it.file.absolutePath }) { entry ->
                            val actions = actionsOf(entry)
                            when {
                                compact -> CompactFileCell(entry, actions, operations, thumbnailLoader)
                                grid -> EntryCell(entry, actions, operations, thumbnailLoader)
                                else -> FileRow(
                                    entry = entry,
                                    actions = actions,
                                    operations = operations,
                                    thumbnailLoader = thumbnailLoader,
                                    showHidden = success.options.showHidden,
                                    location = search?.let { locationOf(entry.file, success.volumeRoot, success.rootLabel(internalLabel)) },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (operations != null) {
            if (selectionMode) {
                SelectionBottomBar(
                    enabled = selected.isNotEmpty(),
                    onCopy = { operations.stage(move = false) },
                    onMove = { operations.stage(move = true) }.takeUnless { readOnly },
                    onZip = { success?.let { nameRequest = zipRequest(selected, it.currentDir) } },
                    onDelete = { operations.delete(selected, offerUndo = true) }.takeUnless { readOnly },
                    onInfo = { operations.showProperties(selected) },
                    share = selected,
                )
            }
            if (staged.isNotEmpty() && !readOnly && success != null) {
                TransferBar(
                    count = staged.size,
                    move = stagedMove,
                    onConfirm = { operations.paste(success.currentDestination()) },
                    onCancel = operations::cancelStage,
                )
            }
        }
    }

    if (operations != null) PropertiesHost(operations)

    val request = nameRequest
    if (operations != null && request != null) {
        NameDialog(
            request = request,
            onSubmit = { name ->
                when (request) {
                    is NameRequest.Rename -> operations.rename(request.entry.file, name)
                    is NameRequest.NewFolder -> operations.createFolder(request.parent, name)
                    is NameRequest.Zip -> operations.zip(request.sources, request.parent, name)
                }
            },
            onDismiss = { nameRequest = null },
        )
    }

    val conflictSource = conflict
    if (operations != null && conflictSource != null) {
        ConflictDialog(
            name = conflictName(conflictSource),
            applyRemaining = applyRemaining,
            onApplyRemainingChange = { applyRemaining = it },
            onSkip = { operations.resolveConflict(ConflictPolicy.SKIP, applyRemaining) },
            onAutoRename = { operations.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining) },
            onReplace = { operations.resolveConflict(ConflictPolicy.REPLACE, false) },
            onCancel = { operations.cancelConflict() },
        )
    }
}

private const val STORAGE_HEADER_KEY = "storage"

private fun LazyGridState.fullyShows(key: Any): Boolean = layoutInfo.visibleItemsInfo.any {
    it.key == key && it.offset.y >= layoutInfo.viewportStartOffset && it.offset.y + it.size.height <= layoutInfo.viewportEndOffset
}

private fun conflictName(source: FileOperationSource): String = when (source) {
    is FileOperationSource.Local -> source.file.name
    is FileOperationSource.Content -> source.name
    is FileOperationSource.Archived -> source.path.substringAfterLast('/')
}
