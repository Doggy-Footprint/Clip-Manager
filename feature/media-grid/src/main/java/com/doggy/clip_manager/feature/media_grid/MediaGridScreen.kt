package com.doggy.clip_manager.feature.media_grid

import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.suggestZipName
import com.doggy.clip_manager.core.data.operation.zipBaseOf
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.operation.ConflictDialog
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.PropertiesHost
import com.doggy.clip_manager.core.operation.SelectionBottomBar
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.ui.FastScrollbar
import com.doggy.clip_manager.core.ui.RoomyGridCells
import java.io.File

internal fun MediaEntry.toSource(): FileOperationSource =
    filePath?.let { FileOperationSource.Local(File(it)) } ?: FileOperationSource.Content(uri, displayName)

@Composable
internal fun MediaGridScreen(
    uiState: MediaGridUiState,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onOpen: (MediaCard) -> Unit,
    modifier: Modifier = Modifier,
    kind: MediaKind = MediaKind.VIDEO,
    openUris: Set<String> = emptySet(),
    viewerOpen: Boolean = false,
    operations: OperationViewModel? = null,
    zipDir: File = Environment.getExternalStorageDirectory(),
    filter: GridFilter = GridFilter(),
    events: GridEvents = GridEvents(),
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val success = (uiState as? MediaGridUiState.Success)?.takeIf { permissionGranted }
    val compact = LocalCompactSideLayer.current

    var enteredBefore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!enteredBefore) operations?.clearSelection()
        enteredBefore = true
    }

    success?.query?.let { StartFromTheTopWhenItChanges(it, gridState) }

    val selectionMode = operations?.selectionMode?.collectAsStateWithLifecycle()?.value ?: false
    val selected = operations?.selected?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val conflict = operations?.conflict?.collectAsStateWithLifecycle()?.value
    var applyRemaining by rememberSaveable { mutableStateOf(false) }
    var zipName by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingLabels by rememberSaveable { mutableStateOf(false) }
    val zipBase = selected.singleOrNull()?.let { zipBaseOf(it.name, isDirectory = false) } ?: stringResource(kind.tabLabel())

    Column(modifier.fillMaxSize()) {
        if (operations != null && selectionMode) {
            SelectionTopBar(
                selectionMode = true,
                count = selected.size,
                onSelect = { operations.enterSelection() },
                onExit = { operations.clearSelection() },
                onSelectAll = success?.let { shown -> { operations.selectAll(shown.cards.flatMap { it.sources }) } },
                onInvert = success?.let { shown -> { operations.selectAll(shown.cards.sourcesOutside(operations.selected.value)) } },
            )
        } else if (success != null) {
            val active = filter.knownIn(success.choices)
            GridToolbar(
                kind = kind,
                filter = active,
                sort = success.query.sort,
                layout = success.layout,
                events = events,
                onOpenFilter = { choosingLabels = true },
                onSelect = operations?.let { it::enterSelection },
                compact = compact,
            )
            if (active.ruleCount > 0) FilterBar(active, success.choices, compact, events.onFilter)
            val resumable = success.resumable?.takeIf { shown -> !viewerOpen && !compact && active == GridFilter() && shown.card.files.none { it.entry.uri in openUris } }
            if (resumable != null) ResumeRow(resumable, onOpen = { onOpen(resumable.card) }, onHide = { events.onHideResumable(resumable) })
        }
        Box(Modifier.weight(1f)) {
            when {
                !permissionGranted -> EmptyState(
                    icon = ClipIcons.Lock,
                    title = stringResource(R.string.feature_media_grid_permission_title),
                    body = stringResource(R.string.feature_media_grid_permission_body),
                    actionLabel = stringResource(R.string.feature_media_grid_permission_action),
                    onAction = onRequestPermission,
                )
                success == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                success.cards.isEmpty() -> EmptyState(
                    icon = ClipIcons.FolderOpen,
                    title = stringResource(
                        if (success.query.filter == GridFilter()) R.string.feature_media_grid_media_empty else R.string.feature_media_grid_no_match,
                    ),
                    body = success.query.filter.search?.takeUnless { it.isBlank() }?.let {
                        stringResource(if (kind == MediaKind.AUDIO) R.string.feature_media_grid_no_match_body_audio else R.string.feature_media_grid_no_match_body)
                    },
                )
                else -> CardGrid(success, if (compact) CardLayout.GRID else success.layout, openUris, operations, selectionMode, selected, onOpen, events.onFavorite, gridState, compact)
            }
        }
        if (operations != null && selectionMode) {
            SelectionBottomBar(
                enabled = selected.isNotEmpty(),
                onCopy = { operations.stage(move = false) },
                onMove = { operations.stage(move = true) },
                onZip = { zipName = suggestZipName(zipBase, zipDir) },
                onDelete = { operations.deleteOfferingShellUndo(selected) },
                onInfo = { operations.showProperties(selected) },
                share = selected,
            )
        }
    }

    if (choosingLabels && success != null) {
        LabelFilterDialog(kind, filter.knownIn(success.choices), success.choices, events.onFilter, onDismiss = { choosingLabels = false })
    }

    if (operations != null) PropertiesHost(operations)

    val pendingZipName = zipName
    if (operations != null && pendingZipName != null) {
        ZipNameDialog(
            dir = zipDir,
            initialName = pendingZipName,
            onSubmit = { name -> operations.zip(selected, zipDir, name) },
            onDismiss = { zipName = null },
        )
    }

    val conflictSource = conflict
    if (operations != null && conflictSource != null) {
        ConflictDialog(
            name = when (conflictSource) {
                is FileOperationSource.Local -> conflictSource.file.name
                is FileOperationSource.Content -> conflictSource.name
                is FileOperationSource.Archived -> conflictSource.path.substringAfterLast('/')
            },
            applyRemaining = applyRemaining,
            onApplyRemainingChange = { applyRemaining = it },
            onSkip = { operations.resolveConflict(ConflictPolicy.SKIP, applyRemaining) },
            onAutoRename = { operations.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining) },
            onReplace = { operations.resolveConflict(ConflictPolicy.REPLACE, false) },
            onCancel = { operations.cancelConflict() },
        )
    }
}

@Composable
private fun CardGrid(
    shown: MediaGridUiState.Success,
    layout: CardLayout,
    openUris: Set<String>,
    operations: OperationViewModel?,
    selectionMode: Boolean,
    selected: List<FileOperationSource>,
    onOpen: (MediaCard) -> Unit,
    onFavorite: ((MediaCard) -> Unit)?,
    gridState: LazyGridState,
    compact: Boolean,
) {
    val gap = dimensionResource(R.dimen.feature_media_grid_image_cell_spacing)
    val side = dimensionResource(if (compact) R.dimen.feature_media_grid_strip_padding else R.dimen.feature_media_grid_side_padding)
    var lastTouchedUri by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = when (layout) {
                CardLayout.GRID -> RoomyGridCells(dimensionResource(R.dimen.feature_media_grid_image_cell_size))
                CardLayout.LIST -> GridCells.Adaptive(minSize = dimensionResource(R.dimen.feature_media_grid_row_min_width))
            },
            state = gridState,
            contentPadding = PaddingValues(start = side, end = side, bottom = dimensionResource(R.dimen.feature_media_grid_side_padding)),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.fillMaxSize(),
        ) {
            sectioned(shown.cards, shown.sections) { cards ->
                items(cards, key = { it.entry.uri }) { card ->
                    val picked = card.isIn(selected)
                    MediaGridCell(
                        card = card,
                        parts = shown.parts,
                        layout = layout,
                        selected = card.files.any { it.entry.uri in openUris } || picked,
                        onClick = {
                            if (operations != null && selectionMode) {
                                operations.toggleTogether(card.sources, selected)
                                lastTouchedUri = card.entry.uri
                            } else {
                                onOpen(card)
                            }
                        },
                        onLongClick = operations?.let {
                            {
                                it.selectAll(it.selected.value + shown.cards.sourcesUpTo(card, lastTouchedUri, it.selected.value))
                                lastTouchedUri = card.entry.uri
                            }
                        },
                        onFavorite = onFavorite?.takeIf { !selectionMode && card.files.all { it.entry.filePath != null } }?.let { { it(card) } },
                        marked = picked.takeIf { selectionMode },
                        played = shown.played[card.entry.uri],
                    )
                }
            }
        }
        FastScrollbar(gridState, Modifier.align(Alignment.TopEnd))
    }
}

private fun OperationViewModel.toggleTogether(sources: List<FileOperationSource>, selected: List<FileOperationSource>) {
    val missing = sources.filterNot { it in selected }
    missing.ifEmpty { sources }.forEach(::toggle)
}

@Composable
private fun StartFromTheTopWhenItChanges(query: GridQuery, gridState: LazyGridState) {
    var placedFor by remember { mutableStateOf(query) }
    SideEffect {
        if (placedFor != query) gridState.requestScrollToItem(0)
        placedFor = query
    }
}
