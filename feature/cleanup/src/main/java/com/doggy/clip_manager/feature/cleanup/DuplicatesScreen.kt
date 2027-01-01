package com.doggy.clip_manager.feature.cleanup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.doggy.clip_manager.core.data.operation.TRASH_RETENTION_DAYS
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.FastScrollbar
import com.doggy.clip_manager.core.ui.RoomyGridCells
import java.io.File

internal const val DUPLICATES_LIST_TAG = "duplicatesList"

@Composable
internal fun DuplicatesScreen(
    state: DuplicatesState,
    onBack: () -> Unit,
    onScan: (ScanScope) -> Unit,
    onStop: () -> Unit,
    onToggle: (FileCopy) -> Unit,
    onMarkAllButSuggested: () -> Unit,
    onUnmarkAll: () -> Unit,
    onDelete: () -> Unit,
    onOpen: (File) -> Unit,
    folderOf: (File) -> String,
    openFile: File?,
    compact: Boolean,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    Column(Modifier.fillMaxSize()) {
        Title(compact, onBack)
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(
                columns = RoomyGridCells(dimensionResource(R.dimen.feature_cleanup_row_min_width)),
                modifier = Modifier.fillMaxSize().testTag(DUPLICATES_LIST_TAG),
                state = gridState,
                contentPadding = PaddingValues(dimensionResource(R.dimen.feature_cleanup_side_padding)),
            ) {
                wide("scopes") { ScopeChips(state, onScan) }
                wide("status") { Status(state, onScan = { onScan(state.scope) }, onStop = onStop) }
                if (state.shown.isNotEmpty()) wide("found") { FoundSummary(state, compact, onMarkAllButSuggested, onUnmarkAll) }
                state.shown.forEach { choice ->
                    wide("group ${choice.group.copies.first().file.path}") { GroupHeader(choice) }
                    items(choice.present, key = { it.file.path }) { copy ->
                        DuplicateCell(
                            copy = copy,
                            choice = choice,
                            folder = folderOf(copy.file),
                            compact = compact,
                            open = copy.file == openFile,
                            onOpen = { onOpen(copy.file) },
                            onToggle = { onToggle(copy) },
                        )
                    }
                }
            }
            FastScrollbar(gridState, Modifier.align(Alignment.TopEnd))
        }
        val doomed = state.doomed
        if (doomed.isNotEmpty()) {
            DeleteBar(
                text = stringResource(R.string.feature_cleanup_marked, doomed.size, sizeText(doomed.sumOf { it.sizeBytes })),
                enabled = true,
                compact = compact,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun Title(compact: Boolean, onBack: () -> Unit) {
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(ClipIcons.ArrowBack, contentDescription = stringResource(R.string.feature_cleanup_back)) }
        Text(
            stringResource(R.string.feature_cleanup_duplicates_title),
            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.feature_cleanup_header_padding)).semantics { heading() },
        )
    }
}

@Composable
private fun ScopeChips(state: DuplicatesState, onScan: (ScanScope) -> Unit) {
    FlowRow(
        Modifier.selectableGroup().padding(horizontal = dimensionResource(R.dimen.feature_cleanup_header_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_chip_spacing)),
    ) {
        ScanScope.entries.forEach { scope ->
            FilterChip(
                selected = scope == state.scope,
                onClick = { if (scope != state.scope) onScan(scope) },
                label = { Text(stringResource(scope.label)) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun Status(state: DuplicatesState, onScan: () -> Unit, onStop: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(dimensionResource(R.dimen.feature_cleanup_note_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_note_padding)),
    ) {
        val phase = state.phase
        if (phase is ScanPhase.Running) ScanProgress(phase.percent)
        Text(statusText(state), style = MaterialTheme.typography.bodyMedium)
        if (state.unreadable > 0) {
            Text(
                stringResource(R.string.feature_cleanup_scan_skipped, state.unreadable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (phase is ScanPhase.Running) {
            TextButton(onClick = onStop) { Text(stringResource(R.string.feature_cleanup_scan_stop)) }
        } else {
            TextButton(onClick = onScan) {
                Text(stringResource(if (phase == ScanPhase.Idle) R.string.feature_cleanup_duplicates_find else R.string.feature_cleanup_scan_again))
            }
        }
    }
}

@Composable
private fun ScanProgress(percent: Int?) {
    if (percent == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
    }
}

@Composable
private fun statusText(state: DuplicatesState): String = when (val phase = state.phase) {
    ScanPhase.Idle -> stringResource(R.string.feature_cleanup_duplicates_intro)
    is ScanPhase.Running ->
        if (phase.percent == null) stringResource(R.string.feature_cleanup_scan_listing) else stringResource(R.string.feature_cleanup_scan_comparing, phase.percent)
    ScanPhase.Stopped -> stringResource(R.string.feature_cleanup_scan_stopped)
    ScanPhase.Failed -> stringResource(R.string.feature_cleanup_failed_title)
    ScanPhase.Finished -> stringResource(if (state.shown.isEmpty()) R.string.feature_cleanup_duplicates_none else R.string.feature_cleanup_scan_finished)
}

@Composable
private fun FoundSummary(state: DuplicatesState, compact: Boolean, onMarkAllButSuggested: () -> Unit, onUnmarkAll: () -> Unit) {
    Column {
        Text(
            stringResource(R.string.feature_cleanup_duplicates_summary, state.shown.size, sizeText(state.spareBytes)),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.feature_cleanup_note_padding)),
        )
        if (!compact) Note(stringResource(R.string.feature_cleanup_trash_note, TRASH_RETENTION_DAYS))
        FlowRow {
            TextButton(onClick = onMarkAllButSuggested) { Text(stringResource(R.string.feature_cleanup_mark_suggested)) }
            if (state.doomed.isNotEmpty()) TextButton(onClick = onUnmarkAll) { Text(stringResource(R.string.feature_cleanup_unmark)) }
        }
    }
}

@Composable
private fun GroupHeader(choice: GroupChoice) {
    Column {
        HorizontalDivider()
        Text(
            stringResource(R.string.feature_cleanup_group, choice.present.size, sizeText(choice.sizeBytes)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(dimensionResource(R.dimen.feature_cleanup_header_padding)).semantics { heading() },
        )
    }
}
