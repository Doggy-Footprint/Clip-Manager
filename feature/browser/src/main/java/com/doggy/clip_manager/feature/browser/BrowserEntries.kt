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
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.formatTimestamp
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.doggy.clip_manager.core.ui.isImageFileName

internal class EntryActions(
    val source: FileOperationSource,
    val selected: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onOpenAsFolder: (() -> Unit)?,
    val onRename: (() -> Unit)?,
    val bookmark: BookmarkAction?,
    val onOpenWith: (() -> Unit)?,
    val onShare: (() -> Unit)?,
)

@Composable
internal fun entryIcon(entry: FileEntry): Pair<ImageVector, Color> = when {
    entry.isDirectory -> ClipIcons.Folder to MaterialTheme.colorScheme.primary
    entry.isVideo -> ClipIcons.Video to MaterialTheme.colorScheme.secondary
    else -> ClipIcons.File to MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun hasThumbnail(entry: FileEntry): Boolean =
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

internal fun opensOnTap(entry: FileEntry): Boolean =
    entry.isDirectory || entry.isVideo || isArchiveName(entry.file.name) || ViewerKind.of(entry.file.name) != ViewerKind.UNSUPPORTED

@Composable
internal fun selectionColor(selected: Boolean): Color =
    if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent

@Composable
internal fun FileRow(
    entry: FileEntry,
    actions: EntryActions,
    operations: OperationViewModel?,
    thumbnailLoader: ThumbnailLoader,
    showHidden: Boolean = false,
    location: String? = null,
) {
    val (icon, tint) = entryIcon(entry)
    val details = location ?: entryDetails(entry, showHidden)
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
        trailingContent = operations?.let { { EntryMenuButton(entry, actions, it) } },
        colors = ListItemDefaults.colors(containerColor = selectionColor(actions.selected)),
        modifier = Modifier.combinedClickable(
            enabled = operations != null || opensOnTap(entry),
            onClick = actions.onClick,
            onLongClick = actions.onLongClick,
        ),
    )
}

@Composable
internal fun CompactFileCell(
    entry: FileEntry,
    actions: EntryActions,
    operations: OperationViewModel?,
    thumbnailLoader: ThumbnailLoader,
) {
    val (icon, tint) = entryIcon(entry)
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .background(selectionColor(actions.selected))
                .combinedClickable(
                    enabled = operations != null || opensOnTap(entry),
                    onClick = actions.onClick,
                    onLongClick = { if (operations != null) menuExpanded = true },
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
        if (operations != null) EntryMenu(expanded = menuExpanded, onDismiss = { menuExpanded = false }, entry = entry, actions = actions, operations = operations)
    }
}
