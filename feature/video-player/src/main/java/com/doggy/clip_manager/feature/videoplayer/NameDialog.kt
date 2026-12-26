package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.launch

@Composable
internal fun NameDialog(
    title: String,
    initial: TextFieldValue,
    keyboard: KeyboardOptions,
    hint: String?,
    onSubmit: suspend (String) -> Int?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(initial) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val submit: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                error = onSubmit(input.text)
                busy = false
                if (error == null) onDismiss()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LaunchedEffect(Unit) { focus.requestFocus() }
            val note = error?.let { stringResource(it) } ?: hint
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                singleLine = true,
                isError = error != null,
                supportingText = note?.let { { Text(it) } },
                keyboardOptions = keyboard.copy(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.focusRequester(focus).testTag("nameField"),
            )
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = !busy) { Text(stringResource(R.string.feature_video_player_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_video_player_cancel)) }
        },
    )
}
