package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.zipStemLength
import com.doggy.clip_manager.core.designsystem.component.KeyboardSafeDialog
import kotlinx.coroutines.launch
import java.io.File

const val NAME_FIELD_TAG = "nameField"

val fileNameKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Text,
)

private val FieldTopGap = 8.dp

@Composable
fun NameDialog(
    title: String,
    initial: TextFieldValue,
    onSubmit: suspend (String) -> Int?,
    onDismiss: () -> Unit,
    keyboard: KeyboardOptions = fileNameKeyboard,
    confirmLabel: String = stringResource(R.string.core_operation_confirm),
    message: String? = null,
    label: String? = null,
    hint: String? = null,
) {
    val scope = rememberCoroutineScope()
    var input by rememberSaveable(initial, stateSaver = TextFieldValue.Saver) { mutableStateOf(initial) }
    var error by rememberSaveable(initial) { mutableStateOf<Int?>(null) }
    var busy by remember(initial) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val submit: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                val refusal = onSubmit(input.text)
                busy = false
                if (refusal == null) onDismiss() else error = refusal
            }
        }
    }
    KeyboardSafeDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LaunchedEffect(initial) { focus.requestFocus() }
            val note = error?.let { stringResource(it) } ?: hint
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(FieldTopGap)) {
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    label = label?.let { { Text(it) } },
                    singleLine = true,
                    isError = error != null,
                    supportingText = note?.let { { Text(it) } },
                    keyboardOptions = keyboard.copy(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(NAME_FIELD_TAG),
                )
            }
        },
        confirmButton = { TextButton(onClick = submit, enabled = !busy) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.core_operation_cancel)) } },
    )
}

@Composable
fun ZipNameDialog(dir: File, initialName: String, onSubmit: suspend (String) -> NameChange, onDismiss: () -> Unit) {
    NameDialog(
        title = stringResource(R.string.core_operation_zip_title),
        initial = TextFieldValue(initialName, TextRange(0, zipStemLength(initialName))),
        onSubmit = { nameChangeMessage(onSubmit(it), R.string.core_operation_zip_failed) },
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.core_operation_zip_confirm),
        message = stringResource(R.string.core_operation_zip_location, dir.path),
        label = stringResource(R.string.core_operation_zip_name_label),
    )
}
