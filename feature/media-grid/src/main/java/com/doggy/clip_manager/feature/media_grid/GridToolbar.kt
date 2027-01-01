package com.doggy.clip_manager.feature.media_grid

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.MediaKind

internal const val GRID_SEARCH_FIELD_TAG = "gridSearchField"

internal class GridEvents(
    val onFilter: ((GridFilter) -> GridFilter) -> Unit = {},
    val onSort: (GridSort) -> Unit = {},
    val onLayout: (CardLayout) -> Unit = {},
    val onFavorite: ((MediaCard) -> Unit)? = null,
    val onHideResumable: (ResumableCard) -> Unit = {},
)

@Composable
internal fun GridToolbar(
    kind: MediaKind,
    filter: GridFilter,
    sort: SortOrder,
    layout: CardLayout,
    events: GridEvents,
    onOpenFilter: () -> Unit,
    onSelect: (() -> Unit)?,
    compact: Boolean,
) {
    val filterButton = @Composable { FilterButton(filter.ruleCount, onOpenFilter) }
    val search = filter.search
    when {
        search == null && compact -> FlowRow {
            SearchButton(events)
            filterButton()
            SortMenu(kind, sort, events.onSort, iconOnly = true)
            if (onSelect != null) {
                IconButton(onClick = onSelect) {
                    Icon(Icons.Rounded.Checklist, contentDescription = stringResource(R.string.feature_media_grid_select))
                }
            }
        }
        search == null -> BoxWithConstraints {
            val titled = maxWidth >= dimensionResource(R.dimen.feature_media_grid_titled_min_width)
            val height = if (titled) R.dimen.feature_media_grid_title_bar_height else R.dimen.feature_media_grid_touch_target
            Row(Modifier.fillMaxWidth().heightIn(min = dimensionResource(height)), verticalAlignment = Alignment.CenterVertically) {
                if (titled) {
                    Text(
                        stringResource(kind.tabLabel()),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = dimensionResource(R.dimen.feature_media_grid_title_start)),
                    )
                }
                SearchButton(events)
                filterButton()
                SortMenu(kind, sort, events.onSort, iconOnly = false)
                LayoutToggle(layout, events.onLayout)
                if (!titled) Spacer(Modifier.weight(1f))
                if (onSelect != null) TextButton(onClick = onSelect) { Text(stringResource(R.string.feature_media_grid_select), maxLines = 1) }
            }
        }
        compact -> Column {
            Row {
                CloseSearchButton(events)
                filterButton()
            }
            SearchField(search, events, Modifier.fillMaxWidth())
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            CloseSearchButton(events)
            SearchField(search, events, Modifier.weight(1f))
            filterButton()
            SortMenu(kind, sort, events.onSort, iconOnly = true)
        }
    }
}

@Composable
private fun LayoutToggle(layout: CardLayout, onLayout: (CardLayout) -> Unit) {
    when (layout) {
        CardLayout.GRID -> IconButton(onClick = { onLayout(CardLayout.LIST) }) {
            Icon(Icons.AutoMirrored.Rounded.ViewList, contentDescription = stringResource(R.string.feature_media_grid_layout_list))
        }
        CardLayout.LIST -> IconButton(onClick = { onLayout(CardLayout.GRID) }) {
            Icon(Icons.Rounded.GridView, contentDescription = stringResource(R.string.feature_media_grid_layout_grid))
        }
    }
}

@Composable
private fun SearchButton(events: GridEvents) {
    IconButton(onClick = { events.onFilter { it.copy(search = "") } }) {
        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.feature_media_grid_search))
    }
}

@Composable
private fun CloseSearchButton(events: GridEvents) {
    IconButton(onClick = { events.onFilter { it.copy(search = null) } }) {
        Icon(ClipIcons.ArrowBack, contentDescription = stringResource(R.string.feature_media_grid_search_close))
    }
}

@Composable
private fun SearchField(search: String, events: GridEvents, modifier: Modifier) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(search, TextRange(search.length))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (search.isEmpty()) focus.requestFocus() }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            text = typed
            events.onFilter { it.copy(search = typed.text) }
        },
        placeholder = { Text(stringResource(R.string.feature_media_grid_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = modifier.focusRequester(focus).testTag(GRID_SEARCH_FIELD_TAG),
    )
}

@Composable
private fun FilterButton(ruleCount: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Rounded.FilterList,
            contentDescription = if (ruleCount == 0) {
                stringResource(R.string.feature_media_grid_filter)
            } else {
                stringResource(R.string.feature_media_grid_filter_active, ruleCount)
            },
            tint = if (ruleCount == 0) LocalContentColor.current else MaterialTheme.colorScheme.primary,
        )
    }
}

@StringRes
private fun GridSort.label(): Int = when (this) {
    GridSort.VOTES -> R.string.feature_media_grid_sort_votes
    GridSort.NAME -> R.string.feature_media_grid_sort_name
    GridSort.MODIFIED -> R.string.feature_media_grid_sort_modified
    GridSort.SIZE -> R.string.feature_media_grid_sort_size
    GridSort.LENGTH -> R.string.feature_media_grid_sort_length
    GridSort.PLAYED -> R.string.feature_media_grid_sort_played
}

@Composable
private fun SortOrder.label(): String = stringResource(key.label()) + if (descending) " ↓" else " ↑"

@Composable
private fun SortMenu(kind: MediaKind, sort: SortOrder, onSort: (GridSort) -> Unit, iconOnly: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        if (iconOnly) {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.feature_media_grid_sort, sort.label()))
            }
        } else {
            TextButton(onClick = { expanded = true }) { Text(sort.label(), maxLines = 1) }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GridSort.offeredFor(kind).forEach { key ->
                val chosen = key == sort.key
                DropdownMenuItem(
                    text = { Text(if (chosen) sort.label() else stringResource(key.label())) },
                    leadingIcon = { RadioButton(selected = chosen, onClick = null) },
                    onClick = {
                        expanded = false
                        onSort(key)
                    },
                )
            }
        }
    }
}

private class ActiveRule(val key: String, val text: String, val remove: (GridFilter) -> GridFilter)

@Composable
internal fun FilterBar(filter: GridFilter, choices: LabelChoices, compact: Boolean, onFilter: ((GridFilter) -> GridFilter) -> Unit) {
    val tags = choices.tags.mapNotNull { tag ->
        filter.tagRules[tag.id]?.let { rule ->
            ActiveRule("tag-${tag.id}", ruleText(rule, labelText(tag.name, tag.gender))) { it.togglingTag(tag.id, rule) }
        }
    }
    val actors = choices.actors.mapNotNull { actor ->
        filter.actorRules[actor.id]?.let { rule -> ActiveRule("actor-${actor.id}", ruleText(rule, actor.name)) { it.togglingActor(actor.id, rule) } }
    }
    val untagged = if (filter.untaggedOnly) {
        listOf(ActiveRule("untagged", stringResource(R.string.feature_media_grid_filter_untagged)) { it.togglingUntagged() })
    } else {
        emptyList()
    }
    val watchStates = WatchState.entries.filter { it in filter.watchStates }.map { state ->
        ActiveRule("watch-$state", stringResource(state.label())) { it.togglingWatchState(state) }
    }
    val clear = @Composable {
        TextButton(onClick = { onFilter { it.withoutRules() } }) { Text(stringResource(R.string.feature_media_grid_filter_clear), maxLines = 1) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val start = if (compact) 0.dp else dimensionResource(R.dimen.feature_media_grid_side_padding)
        LazyRow(Modifier.weight(1f), contentPadding = PaddingValues(start = start), verticalAlignment = Alignment.CenterVertically) {
            items(watchStates + untagged + tags + actors, key = { it.key }) { active ->
                InputChip(
                    selected = true,
                    onClick = { onFilter(active.remove) },
                    label = { Text(active.text, maxLines = 1) },
                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_media_grid_filter_remove)) },
                    modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.feature_media_grid_image_cell_spacing)),
                )
            }
            if (compact) item(key = "clear") { clear() }
        }
        if (!compact) clear()
    }
}

@Composable
private fun ruleText(rule: LabelRule, name: String) = "${stringResource(rule.label())} $name"

@StringRes
internal fun LabelRule.label(): Int = when (this) {
    LabelRule.INCLUDE -> R.string.feature_media_grid_rule_include
    LabelRule.ANY_OF -> R.string.feature_media_grid_rule_any_of
    LabelRule.EXCLUDE -> R.string.feature_media_grid_rule_exclude
}
