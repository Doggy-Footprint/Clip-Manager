package com.doggy.clip_manager.feature.browser

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.ItemActionsMenu
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.formatTimestamp
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.doggy.clip_manager.core.ui.isImageFileName
import java.io.File

@Composable
private fun entryIcon(entry: FileEntry): Pair<ImageVector, Color> = when {
    entry.isDirectory -> ClipIcons.Folder to MaterialTheme.colorScheme.primary
    entry.isVideo -> ClipIcons.Video to MaterialTheme.colorScheme.secondary
    else -> ClipIcons.File to MaterialTheme.colorScheme.onSurfaceVariant
}

private fun hasThumbnail(entry: FileEntry): Boolean =
    !entry.isDirectory && (entry.isVideo || isImageFileName(entry.file.name))

@Composable
private fun entryDetails(entry: FileEntry, showHidden: Boolean): String {
    val context = LocalContext.current
    val amount = if (entry.isDirectory) {
        entry.children?.let { stringResource(R.string.feature_browser_item_count, it.shown(showHidden)) }
    } else {
        Formatter.formatShortFileSize(context, entry.sizeBytes)
    }
    val modified = entry.modifiedMillis?.let { formatTimestamp(context, it) }
    return listOfNotNull(amount, modified).joinToString(" · ")
}

@Composable
private fun selectionColor(selected: Boolean): Color =
    if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent

@Composable
internal fun FileRow(
    entry: FileEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    operations: OperationViewModel?,
    source: FileOperationSource,
    onOpenAsFolder: (() -> Unit)? = null,
    thumbnailLoader: ThumbnailLoader,
    showHidden: Boolean = false,
    onRename: (() -> Unit)? = null,
) {
    val (icon, tint) = entryIcon(entry)
    var menuExpanded by remember { mutableStateOf(false) }
    val details = entryDetails(entry, showHidden)
    ListItem(
        headlineContent = { Text(entry.file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
        supportingContent = if (details.isEmpty()) null else {
            { Text(details, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        leadingContent = {
            val fallback: @Composable () -> Unit = { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.testTag("entryIcon")) }
            if (hasThumbnail(entry)) {
                MediaThumbnailImage(
                    file = entry.file,
                    contentDescription = entry.file.name,
                    fallback = fallback,
                    loader = thumbnailLoader,
                    modifier = Modifier.size(dimensionResource(R.dimen.feature_browser_row_thumbnail_size)).testTag("entryThumbnail"),
                )
            } else {
                fallback()
            }
        },
        trailingContent = if (operations != null) {
            {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(ClipIcons.MoreVert, contentDescription = stringResource(R.string.feature_browser_item_menu, entry.file.name))
                    }
                    ItemActionsMenu(
                        expanded = menuExpanded,
                        onDismiss = { menuExpanded = false },
                        onCopy = { operations.toggle(source); operations.stage(move = false) },
                        onMove = { operations.toggle(source); operations.stage(move = true) },
                        onZip = { operations.zip(listOf(source), File(entry.file.parentFile, "archive_${System.currentTimeMillis()}.zip")) },
                        onDelete = { operations.delete(listOf(source), offerUndo = true) },
                        onInfo = { operations.showProperties(listOf(source)) },
                        onOpenAsFolder = onOpenAsFolder,
                        onRename = onRename,
                    )
                }
            }
        } else null,
        colors = ListItemDefaults.colors(containerColor = selectionColor(selected)),
        modifier = Modifier.combinedClickable(
            enabled = entry.isDirectory || entry.isVideo || isArchiveName(entry.file.name) || ViewerKind.of(entry.file.name) != ViewerKind.UNSUPPORTED,
            onClick = onClick,
            onLongClick = { onLongClick(); if (operations != null) menuExpanded = true },
        ),
    )
}

@Composable
internal fun CompactFileCell(
    entry: FileEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    operations: OperationViewModel? = null,
    source: FileOperationSource? = null,
    onOpenAsFolder: (() -> Unit)? = null,
    thumbnailLoader: ThumbnailLoader,
    onRename: (() -> Unit)? = null,
) {
    val (icon, tint) = entryIcon(entry)
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .background(selectionColor(selected))
                .combinedClickable(
                    enabled = entry.isDirectory || entry.isVideo || isArchiveName(entry.file.name) || ViewerKind.of(entry.file.name) != ViewerKind.UNSUPPORTED,
                    onClick = onClick,
                    onLongClick = { onLongClick(); if (operations != null) menuExpanded = true },
                )
                .padding(dimensionResource(R.dimen.feature_browser_compact_cell_padding)),
        ) {
            val cellIconModifier = Modifier.size(dimensionResource(R.dimen.feature_browser_compact_icon_size))
            val fallback: @Composable () -> Unit = {
                Icon(icon, contentDescription = entry.file.name, tint = tint, modifier = cellIconModifier.testTag("entryIcon"))
            }
            if (hasThumbnail(entry)) {
                MediaThumbnailImage(
                    file = entry.file,
                    contentDescription = entry.file.name,
                    fallback = fallback,
                    loader = thumbnailLoader,
                    modifier = cellIconModifier.testTag("entryThumbnail"),
                )
            } else {
                fallback()
            }
            Text(
                entry.file.name,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (operations != null && source != null) {
            ItemActionsMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                onCopy = { operations.toggle(source); operations.stage(move = false) },
                onMove = { operations.toggle(source); operations.stage(move = true) },
                onZip = { operations.zip(listOf(source), File(entry.file.parentFile, "archive_${System.currentTimeMillis()}.zip")) },
                onDelete = { operations.delete(listOf(source), offerUndo = true) },
                onInfo = { operations.showProperties(listOf(source)) },
                onOpenAsFolder = onOpenAsFolder,
                onRename = onRename,
            )
        }
    }
}
