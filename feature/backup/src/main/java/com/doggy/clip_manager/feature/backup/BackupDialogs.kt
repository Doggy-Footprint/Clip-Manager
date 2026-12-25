package com.doggy.clip_manager.feature.backup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BackupDialogs(viewModel: BackupViewModel, onMerged: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val shown = state) {
        BackupState.Idle, is BackupState.Working -> Unit
        is CheckResult.Ready -> ReadyDialog(shown, onMerge = { viewModel.merge(shown.backup) }, onDismiss = viewModel::dismiss)
        is MergeResult.Merged -> {
            LaunchedEffect(shown) { onMerged() }
            MergedDialog(shown, viewModel::dismiss)
        }
        is ImportRefused -> ResultDialog(R.string.feature_backup_import_title, viewModel::dismiss) {
            Text(shown.reason)
            Text(stringResource(R.string.feature_backup_nothing_changed))
        }
        is ExportResult.Saved -> SavedDialog(shown, viewModel::dismiss)
        is ExportResult.NotSaved -> ResultDialog(R.string.feature_backup_export_title, viewModel::dismiss) {
            Text(stringResource(R.string.feature_backup_not_saved))
            Text(shown.reason)
            if (shown.leavesBrokenFile) Text(stringResource(R.string.feature_backup_broken_file))
        }
    }
}

@Composable
private fun ReadyDialog(ready: CheckResult.Ready, onMerge: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_backup_import_title)) },
        text = {
            DialogText {
                Text(stringResource(R.string.feature_backup_created_at, dateText(ready.backup.createdAtMillis)))
                Column { Holdings(ready) }
                Text(stringResource(R.string.feature_backup_merge_rule))
                PartIds(R.string.feature_backup_unknown_parts, ready.unknownParts)
                PartIds(R.string.feature_backup_missing_parts, ready.backup.missingParts)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_backup_cancel)) } },
        confirmButton = { TextButton(onClick = onMerge) { Text(stringResource(R.string.feature_backup_import)) } },
    )
}

@Composable
private fun Holdings(ready: CheckResult.Ready) {
    if (ready.counts.isEmpty()) Text(stringResource(R.string.feature_backup_no_holdings))
    ready.counts.forEach { (holding, count) -> HoldingRow(holding.label, stringResource(R.string.feature_backup_count, count)) }
    HoldingRow(R.string.feature_backup_holding_app_settings, stringResource(R.string.feature_backup_included))
    if (ready.knownParts > 0) HoldingRow(R.string.feature_backup_holding_parts, stringResource(R.string.feature_backup_count, ready.knownParts))
}

@Composable
private fun HoldingRow(@StringRes label: Int, amount: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), Modifier.weight(1f))
        Text(amount)
    }
}

@Composable
private fun MergedDialog(merged: MergeResult.Merged, onDismiss: () -> Unit) {
    ResultDialog(R.string.feature_backup_import_title, onDismiss) {
        Text(stringResource(if (merged.failures.isEmpty()) R.string.feature_backup_merged else R.string.feature_backup_merged_partly))
        Failures(merged.failures)
        PartIds(R.string.feature_backup_unknown_parts, merged.unknownParts)
        Text(stringResource(R.string.feature_backup_shown_later))
    }
}

@Composable
private fun SavedDialog(saved: ExportResult.Saved, onDismiss: () -> Unit) {
    ResultDialog(R.string.feature_backup_export_title, onDismiss) {
        Text(stringResource(if (saved.failures.isEmpty()) R.string.feature_backup_saved else R.string.feature_backup_saved_partly))
        Failures(saved.failures)
    }
}

@Composable
private fun Failures(failures: List<PartFailure>) = failures.forEach { failure ->
    val name = failure.partId ?: stringResource(R.string.feature_backup_file_info)
    Text(stringResource(R.string.feature_backup_failure, name, failure.reason))
}

@Composable
private fun PartIds(@StringRes message: Int, ids: List<String>) {
    if (ids.isNotEmpty()) Text(stringResource(message, ids.joinToString(", ")))
}

@Composable
private fun ResultDialog(@StringRes title: Int, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { DialogText(content) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_backup_ok)) } },
    )
}

@Composable
private fun DialogText(content: @Composable () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_backup_spacing)),
    ) { content() }
}

@Composable
private fun dateText(millis: Long): String =
    SimpleDateFormat(stringResource(R.string.feature_backup_date_pattern), Locale.KOREA).format(Date(millis))
