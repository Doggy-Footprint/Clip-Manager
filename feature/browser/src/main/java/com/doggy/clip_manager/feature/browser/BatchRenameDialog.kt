package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.DialogProperties

private const val MAX_NUMBER_LENGTH = 6
private val singleWidthWindow = DialogProperties(usePlatformDefaultWidth = false)

@Composable
internal fun BatchRenameDialog(
    count: Int,
    form: RenameForm,
    preview: RenamePreview?,
    applicable: Boolean,
    progress: RenameProgress?,
    undone: RenameResult.Undone?,
    onEdit: (RenameForm) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (progress == null) onDismiss() },
        properties = singleWidthWindow,
        modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.feature_browser_batch_margin)),
        title = { Text(stringResource(R.string.feature_browser_batch_title, count)) },
        text = { if (progress == null) RenameChoices(form, preview, undone, onEdit) else Renaming(progress) },
        confirmButton = {
            if (progress == null) {
                TextButton(onClick = onApply, enabled = applicable) { Text(stringResource(R.string.feature_browser_batch_apply)) }
            }
        },
        dismissButton = {
            TextButton(onClick = if (progress == null) onDismiss else onCancel) { Text(stringResource(R.string.feature_browser_cancel)) }
        },
    )
}

@Composable
private fun Renaming(progress: RenameProgress) {
    Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_batch_spacing))) {
        Text(stringResource(R.string.feature_browser_batch_progress, progress.done, progress.total))
        LinearProgressIndicator(progress = { progress.done.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun RenameChoices(form: RenameForm, preview: RenamePreview?, undone: RenameResult.Undone?, onEdit: (RenameForm) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth().testTag("renamePreview")) {
        item { ModeChips(form.mode) { onEdit(form.copy(mode = it)) } }
        item { FormFields(form, onEdit) }
        item { Summary(preview, undone) }
        if (preview != null) items(preview.rows.sortedBy { it.problem == null }) { PreviewRow(it) }
    }
}

@Composable
private fun ModeChips(selected: RenameMode, onSelect: (RenameMode) -> Unit) {
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_batch_spacing)),
    ) {
        RenameMode.entries.forEach { mode ->
            FilterChip(
                selected = mode == selected,
                onClick = { onSelect(mode) },
                label = { Text(stringResource(mode.label)) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun FormFields(form: RenameForm, onEdit: (RenameForm) -> Unit) {
    Column {
        OutlinedTextField(
            value = form.text,
            onValueChange = { onEdit(form.withText(it)) },
            label = { Text(stringResource(form.mode.field)) },
            singleLine = true,
            keyboardOptions = fileNameKeyboard,
            modifier = Modifier.fillMaxWidth().testTag("renameText"),
        )
        if (form.mode == RenameMode.NUMBER) {
            OutlinedTextField(
                value = form.firstNumber,
                onValueChange = { typed -> onEdit(form.copy(firstNumber = typed.filter { it in '0'..'9' }.take(MAX_NUMBER_LENGTH))) },
                label = { Text(stringResource(R.string.feature_browser_batch_first_number)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("renameFirstNumber"),
            )
        }
    }
}

@Composable
private fun Summary(preview: RenamePreview?, undone: RenameResult.Undone?) {
    val problem = undone?.let { undoneMessage(it) }
        ?: preview?.refused?.takeIf { it > 0 }?.let { stringResource(R.string.feature_browser_batch_refused, it) }
    val text = problem ?: when (val changing = preview?.changing) {
        null -> stringResource(R.string.feature_browser_batch_checking)
        0 -> stringResource(R.string.feature_browser_batch_unchanged)
        else -> stringResource(R.string.feature_browser_batch_changing, changing)
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (problem == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(vertical = dimensionResource(R.dimen.feature_browser_batch_spacing)),
    )
}

@Composable
private fun undoneMessage(undone: RenameResult.Undone): String = when {
    !undone.complete -> stringResource(R.string.feature_browser_batch_stuck)
    undone.failed == null -> stringResource(R.string.feature_browser_batch_cancelled)
    else -> stringResource(R.string.feature_browser_batch_failed, undone.failed)
}

@Composable
private fun PreviewRow(row: RenameRow) {
    val name = row.change.name
    val result = when {
        name.isEmpty() -> stringResource(R.string.feature_browser_batch_no_name)
        row.change.changes -> name
        else -> stringResource(R.string.feature_browser_batch_same_name)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = dimensionResource(R.dimen.feature_browser_batch_row_padding)),
    ) {
        Text(
            row.change.file.name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        Text(
            stringResource(R.string.feature_browser_batch_result, result),
            style = MaterialTheme.typography.bodyMedium,
            color = if (row.change.changes) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        if (row.problem != null) {
            Text(stringResource(row.problem), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}
