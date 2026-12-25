package com.doggy.clip_manager.feature.fileinfo

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.doggy.clip_manager.core.designsystem.component.KeyboardSafeDialog
import com.doggy.clip_manager.core.model.LabelName

internal sealed interface LabelChange {
    val label: StoredLabel

    data class Rename(override val label: StoredLabel) : LabelChange

    data class Merge(override val label: StoredLabel) : LabelChange

    data class Delete(override val label: StoredLabel) : LabelChange
}

@Composable
internal fun LabelChangeDialog(
    change: LabelChange,
    labels: List<StoredLabel>,
    category: LabelCategory,
    viewModel: LabelManagerViewModel,
    onDone: () -> Unit,
) {
    val label = change.label
    val others = labels.filter { it.id != label.id && it.label.gender == label.label.gender }
    when (change) {
        is LabelChange.Rename -> RenameDialog(label, others, onDone) { viewModel.rename(category, label, it) }
        is LabelChange.Merge -> MergeDialog(label, others, onDone) { viewModel.merge(category, label, it) }
        is LabelChange.Delete -> DeleteDialog(label, onDone) { viewModel.delete(category, label) }
    }
}

@Composable
private fun ChangeDialog(
    title: String,
    @StringRes confirm: Int,
    onConfirm: (() -> Unit)?,
    onDone: () -> Unit,
    content: @Composable () -> Unit,
) {
    KeyboardSafeDialog(
        onDismissRequest = onDone,
        title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing))) { content() } },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm?.invoke()
                    onDone()
                },
                enabled = onConfirm != null,
            ) { Text(stringResource(confirm)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.feature_file_info_cancel)) } },
    )
}

@Composable
private fun RenameDialog(label: StoredLabel, others: List<StoredLabel>, onDone: () -> Unit, onRename: (LabelName) -> Unit) {
    val current = label.label.name.text
    var input by remember(label.id) { mutableStateOf(TextFieldValue(current, TextRange(0, current.length))) }
    val focus = remember { FocusRequester() }
    val renamed = Label.parse(input.text, label.label.gender)
    val same = renamed?.let { typed -> others.firstOrNull { it.label.key == typed.key } }
    val rename = renamed?.takeIf { it.name.text != current }?.let { { onRename(it.name) } }
    ChangeDialog(
        title = stringResource(R.string.feature_file_info_manage_rename),
        confirm = if (same == null) R.string.feature_file_info_rename_confirm else R.string.feature_file_info_merge_confirm,
        onConfirm = rename,
        onDone = onDone,
    ) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text(stringResource(R.string.feature_file_info_rename_field)) },
            supportingText = same?.let { { Text(stringResource(R.string.feature_file_info_rename_merges, it.label.name.text)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (rename != null && same == null) {
                        rename()
                        onDone()
                    }
                },
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

@Composable
private fun MergeDialog(label: StoredLabel, others: List<StoredLabel>, onDone: () -> Unit, onMerge: (StoredLabel) -> Unit) {
    var search by remember(label.id) { mutableStateOf("") }
    var targetId by remember(label.id) { mutableStateOf<Long?>(null) }
    val target = others.firstOrNull { it.id == targetId }
    val name = label.label.name.text
    ChangeDialog(
        title = stringResource(R.string.feature_file_info_merge_title, name),
        confirm = R.string.feature_file_info_merge_confirm,
        onConfirm = target?.let { { onMerge(it) } },
        onDone = onDone,
    ) {
        if (others.isEmpty()) {
            Text(stringResource(R.string.feature_file_info_merge_none))
            return@ChangeDialog
        }
        Text(
            if (target == null) {
                stringResource(R.string.feature_file_info_merge_question)
            } else {
                stringResource(R.string.feature_file_info_merge_effect, label.useCount, target.label.name.text, name)
            },
        )
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(stringResource(R.string.feature_file_info_manage_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.heightIn(max = dimensionResource(R.dimen.feature_file_info_merge_list_height)).selectableGroup()) {
            items(others.matching(search), key = { it.id }) { other ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = other.id == targetId, role = Role.RadioButton) { targetId = other.id }
                        .heightIn(min = dimensionResource(R.dimen.feature_file_info_touch_target)),
                ) {
                    RadioButton(selected = other.id == targetId, onClick = null)
                    LabelText(other.label)
                }
            }
        }
    }
}

@Composable
private fun DeleteDialog(label: StoredLabel, onDone: () -> Unit, onDelete: () -> Unit) {
    ChangeDialog(
        title = stringResource(R.string.feature_file_info_delete_title, label.label.name.text),
        confirm = R.string.feature_file_info_manage_delete,
        onConfirm = onDelete,
        onDone = onDone,
    ) {
        Text(
            if (label.useCount == 0) {
                stringResource(R.string.feature_file_info_delete_unused)
            } else {
                stringResource(R.string.feature_file_info_delete_effect, label.useCount)
            },
        )
    }
}
