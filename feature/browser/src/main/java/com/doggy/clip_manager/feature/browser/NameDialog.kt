package com.doggy.clip_manager.feature.browser

import androidx.annotation.StringRes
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
import com.doggy.clip_manager.core.data.operation.InvalidNameReason
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.launch
import java.io.File

internal sealed interface NameRequest {
    data class Rename(val entry: FileEntry) : NameRequest
    data class NewFolder(val parent: File) : NameRequest
    data class Zip(val sources: List<FileOperationSource>, val parent: File) : NameRequest
}

internal val fileNameKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Text,
)

@StringRes
private fun titleOf(request: NameRequest): Int = when (request) {
    is NameRequest.Rename -> R.string.feature_browser_rename
    is NameRequest.NewFolder -> R.string.feature_browser_new_folder
    is NameRequest.Zip -> R.string.feature_browser_zip
}

private fun initialValue(request: NameRequest): TextFieldValue = when (request) {
    is NameRequest.Rename -> {
        val name = request.entry.file.name
        val stem = name.lastIndexOf('.').takeIf { it > 0 && !request.entry.isDirectory } ?: name.length
        TextFieldValue(name, TextRange(0, stem))
    }
    is NameRequest.NewFolder -> TextFieldValue()
    is NameRequest.Zip -> {
        val stem = request.sources.singleOrNull()?.name ?: request.parent.name
        TextFieldValue("$stem.zip", TextRange(0, stem.length))
    }
}

@StringRes
private fun failureMessage(change: NameChange, request: NameRequest): Int? = when (change) {
    is NameChange.Done -> null
    NameChange.AlreadyExists -> R.string.feature_browser_name_taken
    NameChange.Failed -> when (request) {
        is NameRequest.Rename -> R.string.feature_browser_rename_failed
        is NameRequest.NewFolder -> R.string.feature_browser_new_folder_failed
        is NameRequest.Zip -> R.string.feature_browser_zip_failed
    }
    is NameChange.InvalidName -> when (change.reason) {
        InvalidNameReason.EMPTY -> R.string.feature_browser_name_empty
        InvalidNameReason.RESERVED -> R.string.feature_browser_name_reserved
        InvalidNameReason.ILLEGAL_CHARACTER -> R.string.feature_browser_name_illegal_character
        InvalidNameReason.TOO_LONG -> R.string.feature_browser_name_too_long
    }
}

@Composable
internal fun NameDialog(
    request: NameRequest,
    onSubmit: suspend (String) -> NameChange,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var input by remember(request) { mutableStateOf(initialValue(request)) }
    var error by remember(request) { mutableStateOf<Int?>(null) }
    var busy by remember(request) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val submit: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                val message = failureMessage(onSubmit(input.text), request)
                busy = false
                if (message == null) onDismiss() else error = message
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleOf(request))) },
        text = {
            LaunchedEffect(request) { focus.requestFocus() }
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { message -> { Text(stringResource(message)) } },
                keyboardOptions = fileNameKeyboard.copy(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.focusRequester(focus).testTag("nameField"),
            )
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = !busy) { Text(stringResource(R.string.feature_browser_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_browser_cancel)) }
        },
    )
}
