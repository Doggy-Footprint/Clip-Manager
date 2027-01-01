package com.doggy.clip_manager.feature.network

import android.os.Build
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.doggy.clip_manager.core.designsystem.component.KeyboardSafeDialog
import com.doggy.clip_manager.core.operation.fileNameKeyboard

private val passwordKeyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)

@Composable
internal fun ServerDialog(draft: ServerDraft, onChange: (ServerDraft) -> Unit, onSave: () -> Unit, onDismiss: () -> Unit) {
    KeyboardSafeDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (draft.original == null) R.string.feature_network_add else R.string.feature_network_edit_server)) },
        text = {
            KeepFromAutofill()
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_network_field_gap)),
            ) {
                Field(draft.host, R.string.feature_network_field_host, { onChange(draft.copy(host = it)) }, draft.problemIf(DraftProblem.HOST), R.string.feature_network_hint_host)
                Field(draft.share, R.string.feature_network_field_share, { onChange(draft.copy(share = it)) }, draft.problemIf(DraftProblem.SHARE), R.string.feature_network_hint_share)
                GuestChoice(draft.guest) { onChange(draft.copy(guest = it)) }
                if (draft.guest) {
                    Text(
                        stringResource(R.string.feature_network_guest_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Field(draft.user, R.string.feature_network_field_user, { onChange(draft.copy(user = it)) }, draft.problemIf(DraftProblem.USER))
                    Field(
                        value = draft.password,
                        label = R.string.feature_network_field_password,
                        onChange = { onChange(draft.copy(password = it)) },
                        problem = draft.problemIf(DraftProblem.PASSWORD),
                        hint = R.string.feature_network_hint_password.takeIf { draft.keepsPassword },
                        keyboard = passwordKeyboard,
                        shownAs = PasswordVisualTransformation(),
                    )
                }
                Field(draft.name, R.string.feature_network_field_name, { onChange(draft.copy(name = it)) }, problem = null)
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.feature_network_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_network_cancel)) } },
    )
}

private fun ServerDraft.problemIf(field: DraftProblem): DraftProblem? = problem?.takeIf { it == field }

@Composable
private fun KeepFromAutofill() {
    val view = LocalView.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        SideEffect { view.rootView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS }
    }
}

@Composable
private fun Field(
    value: String,
    @StringRes label: Int,
    onChange: (String) -> Unit,
    problem: DraftProblem?,
    @StringRes hint: Int? = null,
    keyboard: KeyboardOptions = fileNameKeyboard,
    shownAs: VisualTransformation = VisualTransformation.None,
) {
    val note = problem?.message ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        supportingText = note?.let { { Text(stringResource(it)) } },
        isError = problem != null,
        singleLine = true,
        keyboardOptions = keyboard,
        visualTransformation = shownAs,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun GuestChoice(guest: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = guest, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = dimensionResource(R.dimen.feature_network_choice_padding)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_network_field_gap)),
    ) {
        Checkbox(checked = guest, onCheckedChange = null)
        Text(stringResource(R.string.feature_network_guest))
    }
}
