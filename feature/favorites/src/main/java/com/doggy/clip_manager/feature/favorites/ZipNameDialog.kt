package com.doggy.clip_manager.feature.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.window.DialogProperties
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.zipStemLength
import com.doggy.clip_manager.core.operation.nameChangeMessage
import kotlinx.coroutines.launch
import java.io.File

internal const val ZIP_NAME_FIELD_TAG = "zipNameField"

private val singleWidthWindow = DialogProperties(usePlatformDefaultWidth = false)

@Composable
internal fun ZipNameDialog(dir: File, initialName: String, onSubmit: suspend (String) -> NameChange, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by rememberSaveable(initialName, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialName, TextRange(0, zipStemLength(initialName))))
    }
    var error by rememberSaveable(initialName) { mutableStateOf<Int?>(null) }
    var busy by remember(initialName) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val submit: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                val message = nameChangeMessage(onSubmit(input.text), R.string.feature_favorites_zip_failed)
                busy = false
                if (message == null) onDismiss() else error = message
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = singleWidthWindow,
        modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.feature_favorites_dialog_margin)),
        title = { Text(stringResource(R.string.feature_favorites_zip_title)) },
        text = {
            LaunchedEffect(Unit) { focus.requestFocus() }
            Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_favorites_dialog_spacing))) {
                Text(stringResource(R.string.feature_favorites_zip_location, dir.path), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.feature_favorites_zip_name_label)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(stringResource(message)) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(ZIP_NAME_FIELD_TAG),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = !busy) { Text(stringResource(R.string.feature_favorites_zip_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_favorites_zip_cancel)) }
        },
    )
}
