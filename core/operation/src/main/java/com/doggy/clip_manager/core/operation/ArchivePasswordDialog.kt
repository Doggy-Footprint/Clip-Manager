package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import java.io.File

data class ArchivePasswordRequest(val archive: File, val wrong: Boolean)

internal fun passwordRequestFor(archive: File, error: Throwable): ArchivePasswordRequest? =
    when ((error as? ArchiveException)?.failure) {
        ArchiveFailure.PASSWORD_REQUIRED -> ArchivePasswordRequest(archive, wrong = false)
        ArchiveFailure.WRONG_PASSWORD -> ArchivePasswordRequest(archive, wrong = true)
        else -> null
    }

@Composable
fun ArchivePasswordHost(operations: OperationViewModel) {
    val request by operations.passwordRequest.collectAsStateWithLifecycle()
    val current = request ?: return
    ArchivePasswordDialog(
        wrong = current.wrong,
        onSubmit = { operations.extract(current.archive, it) },
        onDismiss = operations::dismissPasswordRequest,
    )
}

@Composable
fun ArchivePasswordDialog(wrong: Boolean, onSubmit: (CharArray) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("암호") },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                if (wrong) Text("암호가 올바르지 않습니다")
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(input.toCharArray()) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
