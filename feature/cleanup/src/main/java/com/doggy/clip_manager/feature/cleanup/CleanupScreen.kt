package com.doggy.clip_manager.feature.cleanup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.TRASH_RETENTION_DAYS
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.ui.FastScrollbar
import com.doggy.clip_manager.core.ui.RoomyGridCells
import java.io.File

internal const val TYPE_CHIPS_TAG = "cleanupTypes"
internal const val CLEANUP_LIST_TAG = "cleanupList"

internal val StoredFile.source: FileOperationSource.Local get() = FileOperationSource.Local(file)

@Composable
internal fun CleanupScreen(
    state: ReportState,
    only: StorageType?,
    onShowOnly: (StorageType?) -> Unit,
    onRetry: () -> Unit,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    openFile: File?,
    onOpen: (StoredFile, List<StoredFile>) -> Unit,
    folderOf: (File) -> String,
    operations: OperationViewModel,
    compact: Boolean,
    gridState: LazyGridState = rememberLazyGridState(),
    duplicatesEntry: @Composable () -> Unit = {},
) {
    when {
        !permissionGranted -> EmptyState(
            icon = ClipIcons.Lock,
            title = stringResource(R.string.feature_cleanup_permission_title),
            body = stringResource(R.string.feature_cleanup_permission_body),
            actionLabel = stringResource(R.string.feature_cleanup_permission_action),
            onAction = onRequestPermission,
        )
        state is ReportState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        state is ReportState.Failed -> EmptyState(
            icon = ClipIcons.Folder,
            title = stringResource(R.string.feature_cleanup_failed_title),
            body = stringResource(R.string.feature_cleanup_failed_body),
            actionLabel = stringResource(R.string.feature_cleanup_retry),
            onAction = onRetry,
        )
        state is ReportState.Ready -> Report(state.report, only, onShowOnly, openFile, onOpen, folderOf, operations, compact, gridState, duplicatesEntry)
    }
}

@Composable
private fun Report(
    report: StorageReport,
    only: StorageType?,
    onShowOnly: (StorageType?) -> Unit,
    openFile: File?,
    onOpen: (StoredFile, List<StoredFile>) -> Unit,
    folderOf: (File) -> String,
    operations: OperationViewModel,
    compact: Boolean,
    gridState: LazyGridState,
    duplicatesEntry: @Composable () -> Unit,
) {
    val selectionMode by operations.selectionMode.collectAsStateWithLifecycle()
    val selected by operations.selected.collectAsStateWithLifecycle()
    val large = remember(report, only) { report.largeFiles(only) }
    Column(Modifier.fillMaxSize()) {
        if (selectionMode) {
            SelectionTopBar(
                selectionMode = true,
                count = selected.size,
                onSelect = operations::enterSelection,
                onExit = operations::clearSelection,
                onSelectAll = { operations.selectAll(large.shown.map { it.source }) },
            )
        }
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(
                columns = RoomyGridCells(dimensionResource(R.dimen.feature_cleanup_row_min_width)),
                modifier = Modifier.fillMaxSize().testTag(CLEANUP_LIST_TAG),
                state = gridState,
                contentPadding = PaddingValues(dimensionResource(R.dimen.feature_cleanup_side_padding)),
            ) {
                wide("space") { SpaceCard(report, compact) }
                wide("duplicates") { duplicatesEntry() }
                wide("title") { LargeFilesTitle(compact, canSelect = large.shown.isNotEmpty() && !selectionMode, onSelect = operations::enterSelection) }
                wide("types") { TypeChips(only, onShowOnly) }
                if (large.shown.isEmpty()) {
                    wide("empty") { NoLargeFiles(only) }
                } else {
                    if (!compact) wide("note") { Note(stringResource(R.string.feature_cleanup_trash_note, TRASH_RETENTION_DAYS)) }
                    if (large.total > large.shown.size) {
                        wide("capped") { Note(stringResource(R.string.feature_cleanup_large_capped, large.shown.size, large.total)) }
                    }
                }
                items(large.shown, key = { it.file.path }) { stored ->
                    LargeFileCell(
                        stored = stored,
                        folder = folderOf(stored.file),
                        compact = compact,
                        actions = CellActions(
                            selected = stored.source in selected,
                            selecting = selectionMode,
                            open = stored.file == openFile,
                            onClick = { if (selectionMode) operations.toggle(stored.source) else onOpen(stored, large.shown) },
                            onLongClick = { operations.beginSelection(stored.source) },
                        ),
                    )
                }
            }
            FastScrollbar(gridState, Modifier.align(Alignment.TopEnd))
        }
        if (selectionMode) {
            val chosen = large.shown.filter { it.source in selected }
            DeleteBar(
                text = stringResource(R.string.feature_cleanup_selected_size, sizeText(chosen.sumOf { it.sizeBytes })),
                enabled = chosen.isNotEmpty(),
                compact = compact,
                onDelete = { operations.deleteOfferingShellUndo(chosen.map { it.source }) },
            )
        }
    }
}

internal fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun LargeFilesTitle(compact: Boolean, canSelect: Boolean, onSelect: () -> Unit) {
    val padding = dimensionResource(R.dimen.feature_cleanup_header_padding)
    FlowRow(Modifier.fillMaxWidth().padding(start = padding), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.feature_cleanup_large_title),
            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(vertical = padding).semantics { heading() },
        )
        if (canSelect) TextButton(onClick = onSelect) { Text(stringResource(R.string.feature_cleanup_select)) }
    }
}

@Composable
private fun TypeChips(only: StorageType?, onShowOnly: (StorageType?) -> Unit) {
    val choices = listOf(null) + StorageType.entries
    LazyRow(
        modifier = Modifier.selectableGroup().testTag(TYPE_CHIPS_TAG),
        state = rememberLazyListState(initialFirstVisibleItemIndex = choices.indexOf(only)),
        contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.feature_cleanup_header_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_chip_spacing)),
    ) {
        items(choices) { type ->
            FilterChip(
                selected = type == only,
                onClick = { onShowOnly(type) },
                label = { Text(stringResource(type?.label ?: R.string.feature_cleanup_all)) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun NoLargeFiles(only: StorageType?) {
    Text(
        if (only == null) {
            stringResource(R.string.feature_cleanup_large_empty)
        } else {
            stringResource(R.string.feature_cleanup_large_empty_type, stringResource(only.label))
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = dimensionResource(R.dimen.feature_cleanup_empty_padding)),
    )
}

@Composable
internal fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(dimensionResource(R.dimen.feature_cleanup_note_padding)),
    )
}

@Composable
internal fun DeleteBar(text: String, enabled: Boolean, compact: Boolean, onDelete: () -> Unit) {
    val size = @Composable { modifier: Modifier -> Text(text, style = MaterialTheme.typography.labelLarge, modifier = modifier) }
    val delete = @Composable {
        FilledTonalButton(onClick = onDelete, enabled = enabled) { Text(stringResource(R.string.feature_cleanup_delete), maxLines = 1) }
    }
    val padding = Modifier.fillMaxWidth().padding(dimensionResource(R.dimen.feature_cleanup_note_padding))
    if (compact) {
        Column(padding, horizontalAlignment = Alignment.CenterHorizontally) {
            size(Modifier)
            delete()
        }
    } else {
        Row(padding, verticalAlignment = Alignment.CenterVertically) {
            size(Modifier.weight(1f))
            delete()
        }
    }
}
