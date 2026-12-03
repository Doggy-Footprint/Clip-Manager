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

@Composable
internal fun TransferProgressHost(operations: OperationViewModel) {
    val progress by operations.transfer.collectAsStateWithLifecycle()
    val move by operations.stagedMove.collectAsStateWithLifecycle()
    val running = progress != null
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        shown = false
        if (running) {
            delay(SHOW_AFTER_MILLIS)
            shown = true
        }
    }
    val current = progress
    if (shown && current != null) TransferDialog(current, move, onCancel = operations::cancelTransfer)
}

@Composable
fun TransferDialog(progress: TransferProgress, move: Boolean, onCancel: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(if (move) "이동 중" else "복사 중") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(progress.currentName ?: "준비 중…", maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress.bytesTotal > 0L) {
                    LinearProgressIndicator(
                        progress = { (progress.bytesDone.toFloat() / progress.bytesTotal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Text(
                    "파일 ${progress.filesDone}/${progress.filesTotal} · " +
                        "${Formatter.formatShortFileSize(context, progress.bytesDone)}/${Formatter.formatShortFileSize(context, progress.bytesTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("취소") } },
    )
}
