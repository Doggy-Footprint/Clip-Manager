package com.doggy.clip_manager.feature.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

@StringRes
private fun sortLabel(key: SortKey): Int = when (key) {
    SortKey.NAME -> R.string.feature_browser_sort_name
    SortKey.DATE -> R.string.feature_browser_sort_date
    SortKey.SIZE -> R.string.feature_browser_sort_size
    SortKey.TYPE -> R.string.feature_browser_sort_type
}

private val directions = listOf(
    false to R.string.feature_browser_sort_ascending,
    true to R.string.feature_browser_sort_descending,
)

@Composable
internal fun BrowserActions(
    options: ListingOptions,
    onOptionsChange: (ListingOptions) -> Unit,
    onNewFolder: (() -> Unit)?,
    onSearch: (() -> Unit)?,
    layout: EntryLayout,
    onLayoutChange: ((EntryLayout) -> Unit)?,
    bookmark: BookmarkAction?,
    onOpenComic: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (onOpenComic != null) {
            TextButton(onClick = onOpenComic) { Text(stringResource(R.string.feature_browser_open_as_comic)) }
        }
        if (onSearch != null) {
            IconButton(onClick = onSearch) {
                Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.feature_browser_search))
            }
        }
        if (onLayoutChange != null) LayoutToggle(layout, onLayoutChange)
        SortMenu(options, onOptionsChange)
        MoreMenu(options, onOptionsChange, onNewFolder, bookmark)
    }
}

@Composable
private fun LayoutToggle(layout: EntryLayout, onLayoutChange: (EntryLayout) -> Unit) {
    val next = when (layout) {
        EntryLayout.LIST -> EntryLayout.GRID
        EntryLayout.GRID -> EntryLayout.LIST
    }
    IconButton(onClick = { onLayoutChange(next) }) {
        when (next) {
            EntryLayout.GRID -> Icon(Icons.Rounded.GridView, contentDescription = stringResource(R.string.feature_browser_layout_grid))
            EntryLayout.LIST -> Icon(Icons.AutoMirrored.Rounded.ViewList, contentDescription = stringResource(R.string.feature_browser_layout_list))
        }
    }
}

@Composable
private fun MoreMenu(
    options: ListingOptions,
    onOptionsChange: (ListingOptions) -> Unit,
    onNewFolder: (() -> Unit)?,
    bookmark: BookmarkAction?,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(ClipIcons.MoreVert, contentDescription = stringResource(R.string.feature_browser_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (onNewFolder != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.feature_browser_new_folder)) },
                    onClick = {
                        expanded = false
                        onNewFolder()
                    },
                )
            }
            if (bookmark != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(bookmarkLabel(bookmark.bookmarked))) },
                    onClick = {
                        expanded = false
                        bookmark.toggle()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.feature_browser_show_hidden)) },
                trailingIcon = { Checkbox(checked = options.showHidden, onCheckedChange = null) },
                onClick = {
                    expanded = false
                    onOptionsChange(options.copy(showHidden = !options.showHidden))
                },
            )
        }
    }
}

@Composable
private fun SortMenu(options: ListingOptions, onOptionsChange: (ListingOptions) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val choose = { next: ListingOptions ->
        expanded = false
        onOptionsChange(next)
    }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(stringResource(sortLabel(options.sort)) + if (options.descending) " ↓" else " ↑")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortKey.entries.forEach { key ->
                DropdownMenuItem(
                    text = { Text(stringResource(sortLabel(key))) },
                    leadingIcon = { RadioButton(selected = options.sort == key, onClick = null) },
                    onClick = { choose(options.copy(sort = key)) },
                )
            }
            HorizontalDivider()
            directions.forEach { (descending, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { RadioButton(selected = options.descending == descending, onClick = null) },
                    onClick = { choose(options.copy(descending = descending)) },
                )
            }
        }
    }
}
