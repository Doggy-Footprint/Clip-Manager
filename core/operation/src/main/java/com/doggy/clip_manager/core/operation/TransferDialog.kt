package com.doggy.clip_manager.core.operation

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.TransferProgress
import kotlinx.coroutines.delay

private const val SHOW_AFTER_MILLIS = 500L

enum class TransferKind(val title: String, val cancellable: Boolean = true) {
    COPY("복사 중"),
    MOVE("이동 중"),
    EXTRACT("압축 푸는 중"),
    DELETE("삭제 중"),
    ZIP("압축하는 중"),
    RESTORE("복원 중", cancellable = false),
    EMPTY_TRASH("휴지통 비우는 중", cancellable = false),
    DELETE_FOREVER("완전히 삭제하는 중", cancellable = false),
}

@Composable
internal fun TransferProgressHost(operations: OperationViewModel) {
    val progress by operations.transfer.collectAsStateWithLifecycle()
    val kind by operations.transferKind.collectAsStateWithLifecycle()
    TransferProgressHost(progress, kind, operations::cancelTransfer)
}

@Composable
internal fun TransferProgressHost(progress: TransferProgress?, kind: TransferKind, onCancel: () -> Unit) {
    val running = progress != null
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        shown = false
        if (running) {
            delay(SHOW_AFTER_MILLIS)
            shown = true
        }
    }
    if (shown && progress != null) TransferDialog(progress, kind, onCancel, onHide = { shown = false })
}

@Composable
fun TransferDialog(progress: TransferProgress, kind: TransferKind, onCancel: () -> Unit, onHide: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = if (kind.cancellable) ({}) else onHide,
        properties = DialogProperties(dismissOnBackPress = !kind.cancellable, dismissOnClickOutside = false),
        title = { Text(kind.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(progress.currentName ?: "준비 중…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                val fraction = progress.fraction()
                if (fraction != null) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                val counts = listOfNotNull(
                    "파일 ${progress.filesDone}/${progress.filesTotal}".takeIf { progress.filesTotal > 0 },
                    "${Formatter.formatShortFileSize(context, progress.bytesDone)}/${Formatter.formatShortFileSize(context, progress.bytesTotal)}"
                        .takeIf { progress.bytesTotal > 0L },
                )
                if (counts.isNotEmpty()) {
                    Text(
                        counts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (kind.cancellable) {
                TextButton(onClick = onCancel) { Text("취소") }
            } else {
                TextButton(onClick = onHide) { Text("백그라운드에서 계속") }
            }
        },
    )
}

private fun TransferProgress.fraction(): Float? = when {
    bytesTotal > 0L -> (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f)
    filesTotal > 0 -> (filesDone.toFloat() / filesTotal).coerceIn(0f, 1f)
    else -> null
}
