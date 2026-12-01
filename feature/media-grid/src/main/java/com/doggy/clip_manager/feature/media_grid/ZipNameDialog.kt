package com.doggy.clip_manager.feature.media_grid

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import java.io.File

internal const val ZIP_NAME_FIELD_TAG = "zipNameField"
private const val ZIP_SUFFIX = ".zip"
private const val MAX_NAME_BYTES = 255

internal sealed interface ZipName {
    data class Valid(val target: File) : ZipName
    data class Invalid(@param:StringRes val message: Int) : ZipName
}

internal fun parseZipName(raw: String, dir: File): ZipName {
    val trimmed = raw.trim()
    val name = if (trimmed.endsWith(ZIP_SUFFIX, ignoreCase = true)) trimmed else trimmed + ZIP_SUFFIX
    val message = when {
        name.length == ZIP_SUFFIX.length -> R.string.feature_media_grid_zip_name_empty
        '/' in name || '\u0000' in name -> R.string.feature_media_grid_zip_name_illegal_character
        name.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES -> R.string.feature_media_grid_zip_name_too_long
        File(dir, name).exists() -> R.string.feature_media_grid_zip_name_taken
        else -> return ZipName.Valid(File(dir, name))
    }
    return ZipName.Invalid(message)
}

internal fun defaultZipName(base: String, dir: File): String =
    generateSequence(1) { it + 1 }
        .map { n -> if (n == 1) "$base$ZIP_SUFFIX" else "$base ($n)$ZIP_SUFFIX" }
        .first { !File(dir, it).exists() }

internal fun zipBaseOf(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    return if (dot > 0) fileName.substring(0, dot) else fileName
}

@Composable
internal fun ZipNameDialog(
    dir: File,
    initialName: String,
    onConfirm: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember(initialName) {
        mutableStateOf(TextFieldValue(initialName, TextRange(0, initialName.length - ZIP_SUFFIX.length)))
    }
    var error by remember(initialName) { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }
    val submit: () -> Unit = {
        when (val parsed = parseZipName(input.text, dir)) {
            is ZipName.Valid -> onConfirm(parsed.target)
            is ZipName.Invalid -> error = parsed.message
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_media_grid_zip_title)) },
        text = {
            LaunchedEffect(Unit) { focus.requestFocus() }
            Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_image_cell_spacing))) {
                Text(
                    stringResource(R.string.feature_media_grid_zip_location, dir.path),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.feature_media_grid_zip_name_label)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(stringResource(message)) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.focusRequester(focus).testTag(ZIP_NAME_FIELD_TAG),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = submit) { Text(stringResource(R.string.feature_media_grid_zip_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_media_grid_zip_cancel)) }
        },
    )
}
