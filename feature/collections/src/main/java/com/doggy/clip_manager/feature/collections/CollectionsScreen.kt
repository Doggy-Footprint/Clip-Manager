package com.doggy.clip_manager.feature.collections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionBottomBar
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.ui.FastScrollbar

internal const val COLLECTION_CHIPS_TAG = "collectionChips"

@Composable
internal fun CollectionsScreen(
    shelf: Shelf,
    onShow: (FileCollection) -> Unit,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    onRetry: () -> Unit,
    openRequest: OpenRequest?,
    onOpen: (CollectedFile) -> Unit,
    onOpenFolder: (CollectedFile) -> Unit,
    onZip: () -> Unit,
    operations: OperationViewModel,
    compact: Boolean,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val selected by operations.selected.collectAsStateWithLifecycle()

    if (!permissionGranted) {
        return Notice(
            compact = compact,
            icon = ClipIcons.Lock,
            title = stringResource(R.string.feature_collections_permission_title),
            body = stringResource(R.string.feature_collections_permission_body),
            actionLabel = stringResource(R.string.feature_collections_permission_action),
            onAction = onRequestPermission,
        )
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(shelf, onShow, compact, selectionMode, selected, operations)
        Box(Modifier.weight(1f)) {
            when (val contents = shelf.contents) {
                Contents.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                Contents.Failed -> Notice(
                    compact = compact,
                    icon = Icons.Rounded.ErrorOutline,
                    title = stringResource(R.string.feature_collections_failed_title),
                    actionLabel = stringResource(R.string.feature_collections_failed_action),
                    onAction = onRetry,
                )
                is Contents.Found -> if (contents.groups.isEmpty()) {
                    Notice(compact, Icons.Rounded.CollectionsBookmark, stringResource(shelf.collection.emptyText))
                } else {
                    FileGrid(contents.groups, compact, gridState) { file ->
                        FileActions(
                            selected = file.source in selected,
                            selecting = selectionMode,
                            open = openRequest != null && file.request == openRequest,
                            onClick = { if (selectionMode) operations.toggle(file.source) else onOpen(file) },
                            onLongClick = { operations.beginSelection(file.source) },
                            onOpenFolder = { onOpenFolder(file) },
                        )
                    }
                    FastScrollbar(gridState, Modifier.align(Alignment.TopEnd))
                }
            }
        }
        if (selectionMode) {
            SelectionBottomBar(
                enabled = selected.isNotEmpty(),
                onCopy = { operations.stage(move = false) },
                onMove = { operations.stage(move = true) },
                onZip = onZip,
                onDelete = { operations.deleteOfferingShellUndo(selected) },
                onInfo = { operations.showProperties(selected) },
                share = selected,
            )
        }
    }
}

@Composable
private fun TopBar(
    shelf: Shelf,
    onShow: (FileCollection) -> Unit,
    compact: Boolean,
    selectionMode: Boolean,
    selected: List<FileOperationSource>,
    operations: OperationViewModel,
) {
    val selection = @Composable { modifier: Modifier ->
        SelectionTopBar(
            selectionMode = selectionMode,
            count = selected.size,
            onSelect = operations::enterSelection,
            onExit = operations::clearSelection,
            modifier = modifier,
            onSelectAll = { operations.selectAll(shelf.files.map { it.source }) },
            onInvert = { operations.selectAll(shelf.files.map { it.source }.filterNot { it in selected }) },
        )
    }
    val selectable = shelf.files.isNotEmpty()
    when {
        selectionMode -> selection(Modifier)
        compact -> {
            if (selectable) selection(Modifier)
            CollectionChips(shelf.collection, onShow)
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            CollectionChips(shelf.collection, onShow, Modifier.weight(1f))
            if (selectable) selection(Modifier.width(IntrinsicSize.Max))
        }
    }
}

@Composable
private fun CollectionChips(shown: FileCollection, onShow: (FileCollection) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier.selectableGroup().testTag(COLLECTION_CHIPS_TAG),
        state = rememberLazyListState(initialFirstVisibleItemIndex = shown.ordinal),
        contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.feature_collections_chips_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_collections_chip_spacing)),
    ) {
        items(FileCollection.entries) { collection ->
            FilterChip(
                selected = collection == shown,
                onClick = { onShow(collection) },
                label = { Text(stringResource(collection.label)) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun FileGrid(groups: List<FileGroup>, compact: Boolean, gridState: LazyGridState, actionsOf: (CollectedFile) -> FileActions) {
    LazyVerticalGrid(
        columns = if (compact) GridCells.Fixed(1) else GridCells.Adaptive(dimensionResource(R.dimen.feature_collections_row_min_width)),
        modifier = Modifier.fillMaxSize(),
        state = gridState,
        contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.feature_collections_grid_side_padding)),
    ) {
        groups.forEach { (age, files) ->
            if (age != null) item(key = age.name, span = { GridItemSpan(maxLineSpan) }) { AgeHeader(age) }
            items(files, key = { it.file.path }) { file ->
                if (compact) FileTile(file, actionsOf(file)) else FileRow(file, actionsOf(file))
            }
        }
    }
}

@Composable
private fun AgeHeader(age: FileAge) {
    Text(
        stringResource(age.label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(dimensionResource(R.dimen.feature_collections_header_padding)).semantics { heading() },
    )
}

@Composable
private fun Notice(
    compact: Boolean,
    icon: ImageVector,
    title: String,
    body: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    if (!compact) return EmptyState(icon = icon, title = title, body = body, actionLabel = actionLabel, onAction = onAction)
    Column(
        Modifier.fillMaxWidth().padding(dimensionResource(R.dimen.feature_collections_notice_padding)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        actionLabel?.let { TextButton(onClick = onAction) { Text(it, textAlign = TextAlign.Center) } }
    }
}
