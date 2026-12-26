package com.doggy.clip_manager.feature.browser

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PictureAsPdf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.operation.formatTimestamp
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.doggy.clip_manager.core.ui.isImageFileName

internal class EntryActions(
    val source: FileOperationSource,
    val readOnly: Boolean,
    val selected: Boolean,
    val playing: Boolean,
    val selecting: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onOpenAsFolder: (() -> Unit)?,
    val onRename: (() -> Unit)?,
    val onZip: (() -> Unit)?,
    val favorite: FavoriteAction?,
    val onOpenWith: (() -> Unit)?,
    val onShare: (() -> Unit)?,
)

@Composable
internal fun entryIcon(entry: FileEntry): Pair<ImageVector, Color> = when {
    entry.isDirectory -> ClipIcons.Folder to MaterialTheme.colorScheme.primary
    entry.isVideo -> ClipIcons.Video to MaterialTheme.colorScheme.secondary
    isArchiveName(entry.file.name) -> Icons.Rounded.FolderZip to MaterialTheme.colorScheme.tertiary
    else -> when (ViewerKind.of(entry.file.name)) {
        ViewerKind.AUDIO -> ClipIcons.Audio to MaterialTheme.colorScheme.secondary
        ViewerKind.IMAGE -> ClipIcons.Image to MaterialTheme.colorScheme.secondary
        ViewerKind.PDF -> Icons.Rounded.PictureAsPdf to MaterialTheme.colorScheme.onSurfaceVariant
        else -> ClipIcons.File to MaterialTheme.colorScheme.onSurfaceVariant
    }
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

@Composable
internal fun rowColor(actions: EntryActions): Color = when {
    actions.selected -> MaterialTheme.colorScheme.secondaryContainer
    actions.playing -> MaterialTheme.colorScheme.surfaceVariant
    else -> Color.Transparent
}

@Composable
internal fun nameColor(playing: Boolean): Color =
    if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified

internal fun Modifier.selectedState(actions: EntryActions): Modifier =
    if (actions.selected) semantics { selected = true } else this

@Composable
internal fun PlayingMark(modifier: Modifier = Modifier) {
    Icon(
        Icons.Rounded.GraphicEq,
        contentDescription = stringResource(R.string.feature_browser_playing),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

@Composable
internal fun FavoriteMark(modifier: Modifier = Modifier) {
    Icon(
        ClipIcons.Favorite,
        contentDescription = stringResource(R.string.feature_browser_favorite),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(dimensionResource(R.dimen.feature_browser_favorite_mark_size)),
    )
}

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
    val favorite = actions.favorite?.favorite == true
    val details = location ?: entryDetails(entry, showHidden)
    ListItem(
        headlineContent = { Text(entry.file.name, color = nameColor(actions.playing), maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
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
        trailingContent = if (favorite || actions.playing || actions.selecting || operations != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (favorite) FavoriteMark()
                    if (actions.playing) PlayingMark()
                    if (actions.selecting) SelectionMark(actions.selected)
                    if (operations != null) EntryMenuButton(entry, actions, operations)
                }
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = rowColor(actions)),
        modifier = Modifier
            .combinedClickable(
                onClick = actions.onClick,
                onLongClick = actions.onLongClick,
            )
            .selectedState(actions),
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
                .background(rowColor(actions))
                .combinedClickable(
                    onClick = actions.onClick,
                    onLongClick = { if (operations != null) menuExpanded = true },
                )
                .selectedState(actions)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (actions.favorite?.favorite == true) FavoriteMark()
                if (actions.playing) PlayingMark(Modifier.size(dimensionResource(R.dimen.feature_browser_playing_mark_size)))
                Text(
                    entry.file.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = nameColor(actions.playing),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actions.selecting) SelectionMark(actions.selected, Modifier.align(Alignment.TopEnd).padding(dimensionResource(R.dimen.feature_browser_mark_padding)))
        if (operations != null) EntryMenu(expanded = menuExpanded, onDismiss = { menuExpanded = false }, entry = entry, actions = actions, operations = operations)
    }
}
