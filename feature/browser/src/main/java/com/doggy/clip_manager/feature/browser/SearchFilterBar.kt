package com.doggy.clip_manager.feature.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource

@StringRes
private fun labelOf(type: EntryType): Int = when (type) {
    EntryType.FOLDER -> R.string.feature_browser_filter_folder
    EntryType.VIDEO -> R.string.feature_browser_filter_video
    EntryType.IMAGE -> R.string.feature_browser_filter_image
    EntryType.AUDIO -> R.string.feature_browser_filter_audio
    EntryType.COMIC -> R.string.feature_browser_filter_comic
    EntryType.DOCUMENT -> R.string.feature_browser_filter_document
    EntryType.ARCHIVE -> R.string.feature_browser_filter_archive
}

@StringRes
private fun labelOf(modified: ModifiedWithin): Int = when (modified) {
    ModifiedWithin.TODAY -> R.string.feature_browser_filter_today
    ModifiedWithin.WEEK -> R.string.feature_browser_filter_week
    ModifiedWithin.MONTH -> R.string.feature_browser_filter_month
    ModifiedWithin.YEAR -> R.string.feature_browser_filter_year
}

@StringRes
private fun labelOf(size: MinSize): Int = when (size) {
    MinSize.MB_10 -> R.string.feature_browser_filter_10_mb
    MinSize.MB_100 -> R.string.feature_browser_filter_100_mb
    MinSize.GB_1 -> R.string.feature_browser_filter_1_gb
}

private class FilterChoice(@StringRes val label: Int, val selected: Boolean, val toggled: SearchFilters)

private fun choicesOf(filters: SearchFilters): List<List<FilterChoice>> = listOf(
    EntryType.entries.map { type ->
        val selected = type in filters.types
        FilterChoice(labelOf(type), selected, filters.copy(types = if (selected) filters.types - type else filters.types + type))
    },
    ModifiedWithin.entries.map { FilterChoice(labelOf(it), filters.modified == it, filters.copy(modified = it.takeIf { filters.modified != it })) },
    MinSize.entries.map { FilterChoice(labelOf(it), filters.minSize == it, filters.copy(minSize = it.takeIf { filters.minSize != it })) },
)

@Composable
private fun keyboardLeavesNoRoom(): Boolean {
    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    return WindowInsets.ime.getBottom(density) > 0 && windowHeight < dimensionResource(R.dimen.feature_browser_filter_min_window_height_with_keyboard)
}

@Composable
internal fun SearchFilterBar(filters: SearchFilters, onFiltersChange: (SearchFilters) -> Unit, compact: Boolean, modifier: Modifier = Modifier) {
    if (keyboardLeavesNoRoom()) return
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = dimensionResource(if (compact) R.dimen.feature_browser_list_padding else R.dimen.feature_browser_places_padding)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_places_spacing)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            choicesOf(filters).forEachIndexed { group, choices ->
                if (group > 0) VerticalDivider(Modifier.height(dimensionResource(R.dimen.feature_browser_filter_divider_height)))
                choices.forEach { choice ->
                    FilterChip(
                        selected = choice.selected,
                        onClick = { onFiltersChange(choice.toggled) },
                        label = { Text(stringResource(choice.label), maxLines = 1) },
                    )
                }
            }
        }
        if (filters.active && !compact) {
            IconButton(onClick = { onFiltersChange(SearchFilters()) }) {
                Icon(Icons.Rounded.FilterListOff, contentDescription = stringResource(R.string.feature_browser_filter_clear))
            }
        }
    }
}
