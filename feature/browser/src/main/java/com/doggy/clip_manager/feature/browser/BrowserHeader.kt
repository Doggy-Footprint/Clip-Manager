package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.designsystem.component.ClipTopAppBar
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.designsystem.R as DesignR
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionTopBar
import java.io.File

@Composable
internal fun BrowserHeader(
    success: BrowserUiState.Success?,
    compact: Boolean,
    selectionMode: Boolean,
    selectedCount: Int,
    operations: OperationViewModel?,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onNavigateUp: () -> Unit,
    onPlaceClick: (Place) -> Unit,
    onOptionsChange: ((ListingOptions) -> Unit)?,
    onLayoutChange: ((EntryLayout) -> Unit)?,
    onNewFolder: (parent: File) -> Unit,
    onOpenComic: (ArchiveLocation) -> Unit,
    search: FolderSearch?,
    onSearchChange: ((String?) -> Unit)?,
    onSearchFiltersChange: ((SearchFilters) -> Unit)?,
    favorites: FavoriteControls?,
) {
    val internalLabel = stringResource(R.string.feature_browser_storage_root)
    val searching = search != null && onSearchChange != null
    val onUp = if (success?.isAtRoot == false) onNavigateUp else null
    Column {
        ToolsAndHeading(
            selectionMode = selectionMode,
            tools = {
                Row(
                    Modifier.padding(start = dimensionResource(R.dimen.feature_browser_header_tools_start_padding)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOptionsChange != null && success != null && !compact && !selectionMode) {
                        val local = success.archive == null
                        BrowserActions(
                            options = success.options,
                            onOptionsChange = onOptionsChange,
                            onNewFolder = if (operations != null && local) { { onNewFolder(success.currentDir) } } else null,
                            onSearch = if (onSearchChange != null && local && search == null) { { onSearchChange("") } } else null,
                            layout = success.layout,
                            onLayoutChange = onLayoutChange,
                            favorite = if (local && !success.isAtRoot) favorites?.of(success.currentDir, kind = null) else null,
                            onOpenComic = success.archive?.takeIf { it.picturesOnly }?.let { archive -> { onOpenComic(archive) } },
                        )
                    }
                    if (operations != null) {
                        SelectionTopBar(
                            selectionMode = selectionMode,
                            count = selectedCount,
                            onSelect = { operations.enterSelection() },
                            onExit = { operations.clearSelection() },
                            modifier = Modifier.weight(1f),
                            onSelectAll = if (success != null) onSelectAll else null,
                            onInvert = if (success != null && !compact) onInvert else null,
                        )
                    }
                }
            },
            heading = {
                when {
                    searching -> SearchField(search.query, onQueryChange = onSearchChange, onClose = { onSearchChange(null) }, compact = compact)
                    !compact -> ClipTopAppBar(
                        title = success?.title(internalLabel) ?: stringResource(R.string.feature_browser_title),
                        onNavigateUp = onUp,
                    )
                    onUp != null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        IconButton(onClick = onUp) { Icon(ClipIcons.ArrowBack, contentDescription = stringResource(DesignR.string.clip_navigate_up)) }
                    }
                }
            },
        )
        if (searching && onSearchFiltersChange != null) SearchFilterBar(search.filters, onSearchFiltersChange, compact)
        if (success != null && !compact && !searching) {
            if (!success.isAtRoot) Breadcrumbs(success.crumbs(internalLabel), onCrumbClick = onPlaceClick)
            val storages = if (success.volumes.isEmpty()) null else Storages(StorageVolume(internalLabel, success.root), success.volumes, success.volumeRoot)
            val pinned = favorites?.folders.orEmpty()
            if (storages != null || pinned.isNotEmpty()) {
                PlacesBar(
                    storages = storages,
                    favorites = pinned,
                    current = success.location,
                    onOpen = { onPlaceClick(Place.Folder(it)) },
                    onForget = { favorites?.onChange?.invoke(it, null, false) },
                )
            }
        }
    }
}

private fun BrowserUiState.Success.title(internalLabel: String): String = when {
    archive != null -> if (archive.path.isEmpty()) archive.source.name else "${archive.source.name}/${archive.path}"
    isAtRoot -> rootLabel(internalLabel)
    else -> currentDir.name
}

@Composable
private fun ToolsAndHeading(selectionMode: Boolean, tools: @Composable () -> Unit, heading: @Composable () -> Unit) {
    val oneRowMinWidth = dimensionResource(R.dimen.feature_browser_header_one_row_min_width)
    Layout(contents = listOf(tools, heading)) { (toolsContent, headingContent), constraints ->
        val width = constraints.maxWidth
        val oneRow = width >= oneRowMinWidth.roundToPx()
        val toolsRow = toolsContent.single()
        val toolsWidth = when {
            !oneRow -> width
            selectionMode -> width / 2
            else -> toolsRow.maxIntrinsicWidth(Constraints.Infinity)
        }
        val headingWidth = if (oneRow) width - toolsWidth else width
        val placedTools = toolsRow.measure(Constraints.fixedWidth(toolsWidth))
        val placedHeading = headingContent.map { it.measure(Constraints.fixedWidth(headingWidth)) }
        val headingHeight = placedHeading.maxOfOrNull { it.height } ?: 0
        val height = if (oneRow) maxOf(placedTools.height, headingHeight) else placedTools.height + headingHeight
        layout(width, height) {
            if (oneRow) {
                placedHeading.forEach { it.placeRelative(0, (height - it.height) / 2) }
                placedTools.placeRelative(headingWidth, (height - placedTools.height) / 2)
            } else {
                placedTools.placeRelative(0, 0)
                placedHeading.forEach { it.placeRelative(0, placedTools.height) }
            }
        }
    }
}
