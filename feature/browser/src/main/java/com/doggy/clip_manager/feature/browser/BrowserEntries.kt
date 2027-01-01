package com.doggy.clip_manager.feature.browser

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.operation.formatTimestamp
import com.doggy.clip_manager.core.ui.ThumbnailLoader

internal class EntryActions(
    val source: FileOperationSource,
    val readOnly: Boolean,
    val selected: Boolean,
    val playing: Boolean,
    val selecting: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onSelectRange: (() -> Unit)?,
    val onOpenAsFolder: (() -> Unit)?,
    val onRename: (() -> Unit)?,
    val onZip: (() -> Unit)?,
    val favorite: FavoriteAction?,
    val onOpenWith: (() -> Unit)?,
    val onShare: (() -> Unit)?,
    val onCopyPath: (() -> Unit)?,
)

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
    val details = location ?: entryDetails(entry, showHidden)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(rowColor(actions))
            .combinedClickable(
                onClick = actions.onClick,
                onLongClick = actions.onLongClick,
            )
            .selectedState(actions)
            .padding(dimensionResource(R.dimen.feature_browser_row_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_row_spacing)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryTile(
            entry = entry,
            thumbnailLoader = thumbnailLoader,
            iconSize = dimensionResource(R.dimen.feature_browser_tile_icon_size),
            modifier = Modifier.size(dimensionResource(R.dimen.feature_browser_tile_size)),
        )
        Column(Modifier.weight(1f)) {
            Text(
                entry.file.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = nameColor(actions.playing),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (details.isNotEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (actions.favorite?.favorite == true) FavoriteMark()
            if (actions.playing) PlayingMark()
            if (actions.selecting) SelectionMark(actions.selected)
            if (operations != null) EntryMenuButton(entry, actions, operations)
        }
    }
}

@Composable
internal fun CompactFileCell(
    entry: FileEntry,
    actions: EntryActions,
    operations: OperationViewModel?,
    thumbnailLoader: ThumbnailLoader,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(rowColor(actions))
                .combinedClickable(
                    onClick = actions.onClick,
                    onLongClick = { if (operations != null) menuExpanded = true },
                )
                .selectedState(actions)
                .padding(dimensionResource(R.dimen.feature_browser_compact_cell_padding)),
        ) {
            EntryTile(
                entry = entry,
                thumbnailLoader = thumbnailLoader,
                iconSize = dimensionResource(R.dimen.feature_browser_tile_icon_size),
                modifier = Modifier.size(dimensionResource(R.dimen.feature_browser_tile_size)),
                iconDescription = entry.file.name,
            )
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
