package com.doggy.clip_manager.feature.fileinfo

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

@Composable
internal fun LabelManagerEntry(viewModel: LabelManagerViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.feature_file_info_manage_summary), style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton(onClick = { open = true }) { Text(stringResource(R.string.feature_file_info_manage_open)) }
    if (open) {
        Dialog({ open = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize()) {
                Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
                    LabelManager(viewModel, onClose = { open = false })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelManager(viewModel: LabelManagerViewModel, onClose: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(LabelCategory.VIDEO_TAGS) }
    var search by rememberSaveable { mutableStateOf("") }
    var change by remember(category) { mutableStateOf<LabelChange?>(null) }
    val labels by remember(viewModel, category) { viewModel.observe(category) }.collectAsStateWithLifecycle(null)
    val padding = dimensionResource(R.dimen.feature_file_info_padding)
    Column(Modifier.widthIn(max = dimensionResource(R.dimen.feature_file_info_manager_max_width)).fillMaxHeight()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(ClipIcons.ArrowBack, stringResource(R.string.feature_file_info_close)) }
            Text(
                stringResource(R.string.feature_file_info_manage_section),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
        }
        PrimaryTabRow(selectedTabIndex = category.ordinal) {
            LabelCategory.entries.forEach {
                Tab(
                    selected = it == category,
                    onClick = { category = it },
                    text = { Text(stringResource(it.title()), maxLines = 1) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(stringResource(R.string.feature_file_info_manage_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(padding),
        )
        labels?.let { all ->
            LabelList(
                known = all,
                search = search,
                onStar = viewModel::setStarred.takeIf { category.tagKind != null },
                onChange = { change = it },
            )
        }
    }
    change?.let { LabelChangeDialog(it, labels.orEmpty(), category, viewModel, onDone = { change = null }) }
}

@StringRes
private fun LabelCategory.title(): Int = tagKind?.title() ?: R.string.feature_file_info_actors

@Composable
private fun LabelList(known: List<StoredLabel>, search: String, onStar: ((StoredLabel, Boolean) -> Unit)?, onChange: (LabelChange) -> Unit) {
    val padding = dimensionResource(R.dimen.feature_file_info_padding)
    val shown = remember(known, search) { known.matching(search) }
    val scroll = rememberLazyListState()
    LaunchedEffect(search) { scroll.scrollToItem(0) }
    LaunchedEffect(shown.firstOrNull()?.id) { if (scroll.firstVisibleItemIndex <= 1) scroll.scrollToItem(0) }
    if (shown.isEmpty()) {
        val note = if (known.isEmpty()) R.string.feature_file_info_manage_empty else R.string.feature_file_info_manage_no_match
        Text(stringResource(note), Modifier.padding(padding))
        return
    }
    LazyColumn(Modifier.fillMaxWidth(), scroll) {
        items(shown, key = { it.id }) { label -> LabelRow(label, onStar?.let { star -> { star(label, it) } }, onChange) }
        item {
            Text(
                stringResource(R.string.feature_file_info_count_scope),
                Modifier.padding(padding),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LabelRow(label: StoredLabel, onStar: ((Boolean) -> Unit)?, onChange: (LabelChange) -> Unit) {
    ListItem(
        headlineContent = { LabelText(label.label) },
        supportingContent = { Text(stringResource(R.string.feature_file_info_manage_use_count, label.useCount)) },
        trailingContent = {
            Row {
                if (onStar != null) {
                    IconToggleButton(checked = label.starred, onCheckedChange = onStar) {
                        Icon(if (label.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.feature_file_info_manage_star))
                    }
                }
                LabelMenu(label, onChange)
            }
        },
    )
}

@Composable
private fun LabelMenu(label: StoredLabel, onChange: (LabelChange) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(ClipIcons.MoreVert, stringResource(R.string.feature_file_info_manage_more, label.label.name.text))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(
                R.string.feature_file_info_manage_rename to LabelChange.Rename(label),
                R.string.feature_file_info_manage_merge to LabelChange.Merge(label),
                R.string.feature_file_info_manage_delete to LabelChange.Delete(label),
            ).forEach { (title, change) ->
                DropdownMenuItem(
                    text = { Text(stringResource(title)) },
                    onClick = {
                        expanded = false
                        onChange(change)
                    },
                )
            }
        }
    }
}
