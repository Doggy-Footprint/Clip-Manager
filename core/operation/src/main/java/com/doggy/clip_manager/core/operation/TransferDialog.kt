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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.doggy.clip_manager.core.data.operation.TransferProgress
import kotlinx.coroutines.delay

enum class TransferKind(val title: String, val finished: String, val cancellable: Boolean = true) {
    COPY("복사 중", "복사를 마쳤습니다"),
    MOVE("이동 중", "이동을 마쳤습니다"),
    EXTRACT("압축 푸는 중", "압축을 풀었습니다"),
    DELETE("삭제 중", "휴지통으로 옮겼습니다"),
    ZIP("압축하는 중", "압축을 마쳤습니다"),
    RESTORE("복원 중", "복원했습니다", cancellable = false),
    EMPTY_TRASH("휴지통 비우는 중", "휴지통을 비웠습니다", cancellable = false),
    DELETE_FOREVER("완전히 삭제하는 중", "완전히 삭제했습니다", cancellable = false),
}

@Composable
internal fun rememberLongEnoughToShow(running: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        shown = false
        if (running) {
            delay(SHOW_AFTER_MILLIS)
            shown = true
        }
    }
    return shown && running
}

@Composable
fun TransferDialog(
    progress: TransferProgress,
    kind: TransferKind,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    pace: TransferPace? = null,
) {
    AlertDialog(
        onDismissRequest = onHide,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(kind.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    progress.currentName ?: stringResource(R.string.core_operation_preparing),
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                TransferProgressLine(progress, Modifier.fillMaxWidth())
                listOfNotNull(countsText(progress), pace?.let { paceText(it) }).forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onHide) { Text(stringResource(R.string.core_operation_hide)) } },
        dismissButton = if (kind.cancellable) ({ TextButton(onClick = onCancel) { Text(stringResource(R.string.core_operation_cancel)) } }) else null,
    )
}

@Composable
internal fun TransferProgressLine(progress: TransferProgress, modifier: Modifier = Modifier) {
    val fraction = progress.fraction()
    if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = modifier) else LinearProgressIndicator(modifier)
}

@Composable
private fun countsText(progress: TransferProgress): String? {
    val context = LocalContext.current
    val files = stringResource(R.string.core_operation_files_done, progress.filesDone, progress.filesTotal)
    val bytes = listOf(progress.bytesDone, progress.bytesTotal).joinToString("/") { Formatter.formatShortFileSize(context, it) }
    return listOfNotNull(files.takeIf { progress.filesTotal > 0 }, bytes.takeIf { progress.bytesTotal > 0L })
        .joinToString(SEPARATOR).ifEmpty { null }
}

@Composable
private fun paceText(pace: TransferPace): String = LocalContext.current.let { context ->
    listOfNotNull(
        stringResource(R.string.core_operation_per_second, Formatter.formatShortFileSize(context, pace.bytesPerSecond)),
        pace.secondsLeft?.let(context.resources::timeLeft),
    ).joinToString(SEPARATOR)
}
