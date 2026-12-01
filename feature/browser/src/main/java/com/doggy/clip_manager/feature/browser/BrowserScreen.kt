package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.doggy.clip_manager.core.designsystem.component.ClipTopAppBar
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PasteBar
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.operation.SelectionBottomBar
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.ui.LocalThumbnailLoader
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import java.io.File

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
    selectedPath: String? = null,
    compact: Boolean = false,
    operations: OperationViewModel? = null,
    onOpenAsFolder: (FileEntry) -> Unit = {},
    thumbnailLoader: ThumbnailLoader = LocalThumbnailLoader.current,
    onOptionsChange: ((ListingOptions) -> Unit)? = null,
    reveal: Set<String> = emptySet(),
    onRevealed: () -> Unit = {},
    search: FolderSearch? = null,
    onSearchChange: ((String?) -> Unit)? = null,
    onPlaceClick: (Place) -> Unit = {},
    scrollMemory: ScrollMemory = remember { ScrollMemory() },
) {
    val success = uiState as? BrowserUiState.Success
    val shown = search?.results ?: success?.entries.orEmpty()
    val rootLabel = stringResource(R.string.feature_browser_storage_root)

    DisposableEffect(Unit) { onDispose { operations?.leaveScreen() } }
    LaunchedEffect(success?.currentDir, success?.archive?.path) { operations?.leaveScreen() }

    val selectionMode = operations?.selectionMode?.collectAsStateWithLifecycle()?.value ?: false
    val selected = operations?.selected?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val staged = operations?.staged?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val conflict = operations?.conflict?.collectAsStateWithLifecycle()?.value
    var applyRemaining by remember { mutableStateOf(false) }
    var nameRequest by remember { mutableStateOf<NameRequest?>(null) }

    fun sourceOf(entry: FileEntry): FileOperationSource = operationSource(entry, success?.archive)

    val location = success?.location
    val folderListState = remember(location) {
        val start = location?.let(scrollMemory::startOf) ?: ListPosition()
        LazyListState(start.index, start.offset)
    }
    LaunchedEffect(location, folderListState) {
        if (location == null) return@LaunchedEffect
        snapshotFlow { ListPosition(folderListState.firstVisibleItemIndex, folderListState.firstVisibleItemScrollOffset) }
            .collect { scrollMemory.keep(location, it) }
    }
    val resultListState = rememberLazyListState()
    val listState = if (search == null) folderListState else resultListState
    LaunchedEffect(reveal, success?.entries, folderListState) {
        val entries = success?.entries.orEmpty()
        val index = entries.indexOfFirst { it.file.absolutePath in reveal }
        if (index < 0) return@LaunchedEffect
        withFrameNanos {}
        if (!folderListState.fullyShows(entries[index].file.absolutePath)) folderListState.animateScrollToItem(index)
        onRevealed()
    }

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
        if (compact) {
            if (permissionGranted && success != null && !success.isAtRoot) {
                IconButton(onClick = onNavigateUp, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(ClipIcons.ArrowBack, contentDescription = null)
                }
            }
        } else if (search != null && onSearchChange != null) {
            SearchField(search.query, onQueryChange = onSearchChange, onClose = { onSearchChange(null) })
        } else {
            ClipTopAppBar(
                title = success?.archive?.let { archive ->
                    if (archive.path.isEmpty()) archive.archive.name else "${archive.archive.name}/${archive.path}"
                } ?: success?.takeUnless { it.isAtRoot }?.currentDir?.name
                    ?: stringResource(R.string.feature_browser_title),
                onNavigateUp = if (permissionGranted && success != null && !success.isAtRoot) onNavigateUp else null,
            )
            if (permissionGranted && success != null) Breadcrumbs(success.crumbs(rootLabel), onCrumbClick = onPlaceClick)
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
                shown.isEmpty() -> EmptyState(
                    icon = ClipIcons.FolderOpen,
                    title = stringResource(R.string.feature_browser_empty_title),
                )
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(shown, key = { it.file.absolutePath }) { entry ->
                        val entrySelected = entry.file.absolutePath == selectedPath ||
                            (operations != null && selected.contains(sourceOf(entry)))
                        val onClick = {
                            if (operations != null && selectionMode) operations.toggle(sourceOf(entry)) else onEntryClick(entry)
                        }
                        val onLongClick = { operations?.beginSelection(sourceOf(entry)) ?: Unit }
                        val openAsFolder: (() -> Unit)? = if (success.archive == null && isArchiveName(entry.file.name)) {
                            { onOpenAsFolder(entry) }
                        } else {
                            null
                        }
                        val rename: (() -> Unit)? = if (success.archive == null) {
                            { nameRequest = NameRequest.Rename(entry) }
                        } else {
                            null
                        }
                        if (compact) {
                            CompactFileCell(
                                entry = entry,
                                selected = entrySelected,
                                onClick = onClick,
                                operations = operations,
                                source = sourceOf(entry),
                                onOpenAsFolder = openAsFolder,
                                thumbnailLoader = thumbnailLoader,
                                onRename = rename,
                            )
                            return@items
                        }
                        FileRow(
                            entry = entry,
                            selected = entrySelected,
                            onClick = onClick,
                            onLongClick = onLongClick,
                            operations = operations,
                            source = sourceOf(entry),
                            onOpenAsFolder = openAsFolder,
                            thumbnailLoader = thumbnailLoader,
                            showHidden = success.options.showHidden,
                            onRename = rename,
                            location = search?.let { locationOf(entry.file, success.root, rootLabel) },
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = dimensionResource(R.dimen.feature_browser_divider_inset)))
                    }
                }
            }
        }
        if (operations != null) {
            if (selectionMode) {
                SelectionBottomBar(
                    enabled = selected.isNotEmpty(),
                    onCopy = { operations.stage(move = false) },
                    onMove = { operations.stage(move = true) },
                    onZip = {
                        val dir = success?.currentDir ?: File(".")
                        operations.zip(selected, File(dir, "archive_${System.currentTimeMillis()}.zip"))
                    },
                    onDelete = { operations.delete(selected, offerUndo = true) },
                    onInfo = { operations.showProperties(selected) },
                )
            }
            val canPasteHere = success?.archive?.readOnly != true
            if (staged.isNotEmpty() && canPasteHere && success != null) {
                PasteBar(onPaste = { operations.paste(success.currentDestination()) })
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

private fun LazyListState.fullyShows(key: Any): Boolean = layoutInfo.visibleItemsInfo.any {
    it.key == key && it.offset >= layoutInfo.viewportStartOffset && it.offset + it.size <= layoutInfo.viewportEndOffset
}

private fun conflictName(source: FileOperationSource): String = when (source) {
    is FileOperationSource.Local -> source.file.name
    is FileOperationSource.Content -> source.name
    is FileOperationSource.Archived -> source.path.substringAfterLast('/')
}
