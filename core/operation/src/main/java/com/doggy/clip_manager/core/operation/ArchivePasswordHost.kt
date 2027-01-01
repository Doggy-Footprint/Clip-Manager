package com.doggy.clip_manager.core.operation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.ui.ArchivePasswordDialog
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
