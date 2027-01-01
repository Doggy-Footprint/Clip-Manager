package com.doggy.clip_manager.feature.network

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.operation.formatTimestamp
import com.doggy.clip_manager.core.ui.FastScrollbar

private val fixedByEditing = setOf(
    RemoteFailure.UNKNOWN_HOST,
    RemoteFailure.NOT_SMB,
    RemoteFailure.LOGIN_REFUSED,
    RemoteFailure.GUEST_INSTEAD,
    RemoteFailure.GUEST_REFUSED,
    RemoteFailure.NO_CREDENTIALS,
    RemoteFailure.NO_SUCH_SHARE,
)

internal class FolderActions(
    val onUp: () -> Unit,
    val onRefresh: () -> Unit,
    val onEditServer: () -> Unit,
    val onEnter: (RemoteEntry) -> Unit,
    val onOpen: (RemoteEntry) -> Unit,
    val onDownload: (List<FileOperationSource>) -> Unit,
    val onShare: (List<FileOperationSource>) -> Unit,
)

@Composable
internal fun FolderScreen(
    title: String,
    location: String?,
    folder: FolderState,
    sourceOf: (RemoteEntry) -> FileOperationSource?,
    gridState: LazyGridState,
    compact: Boolean,
    openRequest: OpenRequest?,
    operations: OperationViewModel,
    actions: FolderActions,
) {
    val selecting by operations.selectionMode.collectAsStateWithLifecycle()
    val selected by operations.selected.collectAsStateWithLifecycle()
    val files = remember(folder) { (folder as? FolderState.Shown)?.entries.orEmpty().filterNot { it.isFolder } }
    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            SelectionTopBar(
                selectionMode = true,
                count = selected.size,
                onSelect = operations::enterSelection,
                onExit = operations::clearSelection,
                onSelectAll = { operations.selectAll(files.mapNotNull(sourceOf)) },
            )
        } else {
            TopBar(title, location, compact, actions, onSelect = operations::enterSelection.takeIf { files.isNotEmpty() })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (folder) {
                FolderState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                FolderState.NotConnected -> Notice(
                    compact = compact,
                    icon = Icons.Rounded.Lan,
                    title = stringResource(R.string.feature_network_not_connected),
                    actionLabel = stringResource(R.string.feature_network_connect),
                    onAction = actions.onRefresh,
                )
                is FolderState.Failed -> Failure(folder.failure, compact, actions)
                is FolderState.Shown -> if (folder.entries.isEmpty()) {
                    Notice(compact, ClipIcons.FolderOpen, stringResource(R.string.feature_network_empty_folder))
                } else {
                    Entries(folder, compact, gridState) { entry ->
                        val source = sourceOf(entry)
                        EntryState(
                            selecting = selecting,
                            selected = source != null && source in selected,
                            open = openRequest is OpenRequest.File && openRequest.source == source,
                            onClick = {
                                when {
                                    !selecting -> if (entry.isFolder) actions.onEnter(entry) else actions.onOpen(entry)
                                    !entry.isFolder && source != null -> operations.toggle(source)
                                }
                            },
                            onLongClick = { if (!entry.isFolder && source != null) operations.beginSelection(source) },
                        )
                    }
                }
            }
        }
        if (selecting) SelectedActions(selected, operations, actions)
    }
}

@Composable
private fun TopBar(title: String, location: String?, compact: Boolean, actions: FolderActions, onSelect: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.onUp) { Icon(ClipIcons.ArrowBack, contentDescription = stringResource(R.string.feature_network_up)) }
        if (!compact) Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            location?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
            }
        }
        IconButton(onClick = actions.onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.feature_network_refresh)) }
        if (!compact) onSelect?.let { TextButton(onClick = it) { Text(stringResource(R.string.feature_network_select)) } }
    }
}

@Composable
private fun Failure(failure: RemoteFailure, compact: Boolean, actions: FolderActions) {
    val edit = failure in fixedByEditing
    Notice(
        compact = compact,
        icon = Icons.Rounded.CloudOff,
        title = stringResource(R.string.feature_network_failed),
        body = stringResource(failure.message),
        actionLabel = stringResource(if (edit) R.string.feature_network_edit_server else R.string.feature_network_retry),
        onAction = if (edit) actions.onEditServer else actions.onRefresh,
    )
}

private class EntryState(val selecting: Boolean, val selected: Boolean, val open: Boolean, val onClick: () -> Unit, val onLongClick: () -> Unit)

@Composable
private fun Entries(folder: FolderState.Shown, compact: Boolean, gridState: LazyGridState, stateOf: (RemoteEntry) -> EntryState) {
    val padding = dimensionResource(R.dimen.feature_network_list_padding)
    Column {
        if (folder.truncated) {
            Text(
                stringResource(R.string.feature_network_truncated, MAX_LISTED_ENTRIES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = padding),
            )
        }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = if (compact) GridCells.Fixed(1) else GridCells.Adaptive(dimensionResource(R.dimen.feature_network_row_min_width)),
                modifier = Modifier.fillMaxSize().padding(horizontal = padding),
                state = gridState,
            ) {
                items(folder.entries, key = { it.name }) { entry -> EntryRow(entry, compact, stateOf(entry)) }
            }
            FastScrollbar(gridState, Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun EntryRow(entry: RemoteEntry, compact: Boolean, state: EntryState) {
    val context = LocalContext.current
    val container = when {
        state.selected -> MaterialTheme.colorScheme.secondaryContainer
        state.open -> MaterialTheme.colorScheme.surfaceVariant
        else -> Color.Transparent
    }
    val mark: (@Composable () -> Unit)? = if (state.selecting && !entry.isFolder) { { SelectionMark(state.selected) } } else null
    val modifier = Modifier
        .clip(MaterialTheme.shapes.medium)
        .background(container)
        .combinedClickable(enabled = !(state.selecting && entry.isFolder), onClick = state.onClick, onLongClick = state.onLongClick)
        .semantics { if (state.selected) selected = true }
    if (compact) return CompactCell(iconOf(entry), entry.name, modifier, mark)
    ListItem(
        headlineContent = { Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
        supportingContent = { Text(factsOf(context, entry), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = { Icon(iconOf(entry), contentDescription = null) },
        trailingContent = mark,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier,
    )
}

private fun factsOf(context: Context, entry: RemoteEntry): String = listOfNotNull(
    if (entry.isFolder) context.getString(R.string.feature_network_folder) else Formatter.formatShortFileSize(context, entry.sizeBytes),
    entry.modifiedMillis?.takeIf { it > 0L }?.let { formatTimestamp(context, it) },
).joinToString(" · ")

private fun iconOf(entry: RemoteEntry): ImageVector = when {
    entry.isFolder -> ClipIcons.Folder
    else -> when (ViewerKind.of(entry.name)) {
        ViewerKind.VIDEO -> ClipIcons.Video
        ViewerKind.AUDIO -> ClipIcons.Audio
        ViewerKind.IMAGE -> ClipIcons.Image
        ViewerKind.PDF, ViewerKind.TEXT, ViewerKind.CBZ, ViewerKind.UNSUPPORTED -> ClipIcons.File
    }
}

@Composable
private fun SelectedActions(selected: List<FileOperationSource>, operations: OperationViewModel, actions: FolderActions) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(
            R.string.feature_network_download to { actions.onDownload(selected) },
            R.string.feature_network_copy to { operations.stage(move = false) },
            R.string.feature_network_share to { actions.onShare(selected) },
            R.string.feature_network_info to { operations.showProperties(selected) },
        ).forEach { (label, onClick) -> TextButton(onClick = onClick, enabled = selected.isNotEmpty()) { Text(stringResource(label)) } }
    }
}
