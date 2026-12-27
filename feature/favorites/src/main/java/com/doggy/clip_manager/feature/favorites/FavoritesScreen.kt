package com.doggy.clip_manager.feature.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionBottomBar
import com.doggy.clip_manager.core.operation.SelectionTopBar
import com.doggy.clip_manager.core.ui.roomyIn
import kotlin.math.ceil

internal const val SECTION_CHIPS_TAG = "favoriteSections"

@Composable
internal fun FavoritesScreen(
    shelf: FavoritesShelf?,
    onShowOnly: (FavoriteSection?) -> Unit,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit,
    openRequest: OpenRequest?,
    onOpen: (FavoriteItem) -> Unit,
    onUnfavorite: (FavoriteItem) -> Unit,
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
            title = stringResource(R.string.feature_favorites_permission_title),
            body = stringResource(R.string.feature_favorites_permission_body),
            actionLabel = stringResource(R.string.feature_favorites_permission_action),
            onAction = onRequestPermission,
        )
    }
    if (shelf == null) {
        return Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
    if (shelf.items.isEmpty()) {
        return Notice(
            compact = compact,
            icon = ClipIcons.FavoriteBorder,
            title = stringResource(R.string.feature_favorites_empty_title),
            body = stringResource(R.string.feature_favorites_empty_body),
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(shelf.only, onShowOnly, compact, selectionMode, selected.size, operations) { operations.selectAll(shelf.shown.filter { it.selectable }.map { it.source }) }
        Box(Modifier.weight(1f)) {
            if (shelf.only != null && shelf.shown.isEmpty()) {
                Notice(compact, shelf.only.icon, stringResource(R.string.feature_favorites_empty_section, stringResource(shelf.only.label)))
            } else {
                SectionGrid(shelf.shown, compact, gridState) { item ->
                    ItemActions(
                        selected = item.source in selected,
                        selecting = selectionMode && item.selectable,
                        open = item is FavoriteItem.Media && item.request == openRequest,
                        onClick = {
                            when {
                                !selectionMode -> onOpen(item)
                                item.selectable -> operations.toggle(item.source)
                            }
                        },
                        onLongClick = { if (item.selectable) operations.beginSelection(item.source) },
                        onUnfavorite = if (selectionMode) null else { { onUnfavorite(item) } },
                    )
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
                deleteLabel = stringResource(R.string.feature_favorites_delete_files),
            )
        }
    }
}

@Composable
private fun TopBar(
    only: FavoriteSection?,
    onShowOnly: (FavoriteSection?) -> Unit,
    compact: Boolean,
    selectionMode: Boolean,
    count: Int,
    operations: OperationViewModel,
    onSelectAll: () -> Unit,
) {
    val selection = @Composable { modifier: Modifier ->
        SelectionTopBar(selectionMode, count, operations::enterSelection, operations::clearSelection, modifier, onSelectAll)
    }
    when {
        selectionMode -> selection(Modifier)
        compact -> {
            selection(Modifier)
            SectionChips(only, onShowOnly)
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            SectionChips(only, onShowOnly, Modifier.weight(1f))
            selection(Modifier.width(IntrinsicSize.Max))
        }
    }
}

@Composable
private fun SectionChips(only: FavoriteSection?, onShowOnly: (FavoriteSection?) -> Unit, modifier: Modifier = Modifier) {
    val choices = listOf(null) + FavoriteSection.entries
    LazyRow(
        modifier = modifier.selectableGroup().testTag(SECTION_CHIPS_TAG),
        state = rememberLazyListState(initialFirstVisibleItemIndex = choices.indexOf(only)),
        contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.feature_favorites_chips_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_favorites_chip_spacing)),
    ) {
        items(choices) { section ->
            FilterChip(
                selected = section == only,
                onClick = { onShowOnly(section) },
                label = { Text(stringResource(section?.label ?: R.string.feature_favorites_all)) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun SectionGrid(shown: List<FavoriteItem>, compact: Boolean, gridState: LazyGridState, actionsOf: (FavoriteItem) -> ItemActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tileWidth = dimensionResource(R.dimen.feature_favorites_tile_min_width).roomyIn(maxWidth)
        val rowTiles = ceil(dimensionResource(R.dimen.feature_favorites_row_min_width) / tileWidth).toInt()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(tileWidth),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.feature_favorites_grid_side_padding)),
        ) {
            shown.groupBy { it.section }.forEach { (section, items) ->
                val asRows = !compact && (section == FavoriteSection.AUDIO || section == FavoriteSection.FOLDERS)
                item(key = section.name, span = { GridItemSpan(maxLineSpan) }) { SectionHeader(section, items.size) }
                items(items, key = { it.file.path }, span = { GridItemSpan(if (asRows) rowSpan(rowTiles, maxLineSpan) else 1) }) { item ->
                    if (asRows) FavoriteRow(item, actionsOf(item)) else FavoriteTile(item, actionsOf(item))
                }
            }
        }
    }
}

private fun rowSpan(rowTiles: Int, columns: Int): Int = if (columns < 2 * rowTiles) columns else rowTiles

@Composable
private fun SectionHeader(section: FavoriteSection, count: Int) {
    Text(
        stringResource(R.string.feature_favorites_section_count, stringResource(section.label), count),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(
                horizontal = dimensionResource(R.dimen.feature_favorites_tile_padding),
                vertical = dimensionResource(R.dimen.feature_favorites_header_padding),
            )
            .semantics { heading() },
    )
}

@Composable
private fun Notice(
    compact: Boolean,
    icon: ImageVector,
    title: String,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    if (compact) {
        Text(
            title,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(dimensionResource(R.dimen.feature_favorites_notice_padding)),
        )
    } else {
        EmptyState(icon = icon, title = title, body = body, actionLabel = actionLabel, onAction = onAction)
    }
}
