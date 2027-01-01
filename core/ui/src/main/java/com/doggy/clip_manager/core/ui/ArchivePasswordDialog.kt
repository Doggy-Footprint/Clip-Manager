package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation

private val passwordKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    imeAction = ImeAction.Done,
)

@Composable
fun ArchivePasswordDialog(wrong: Boolean, onSubmit: (CharArray) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf("") }
    val submit = { onSubmit(input.toCharArray()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.core_ui_archive_password)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                isError = wrong,
                supportingText = if (wrong) ({ Text(stringResource(R.string.core_ui_archive_password_wrong)) }) else null,
                keyboardOptions = passwordKeyboard,
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
        },
        confirmButton = { TextButton(onClick = submit) { Text(stringResource(R.string.core_ui_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.core_ui_cancel)) } },
    )
}
