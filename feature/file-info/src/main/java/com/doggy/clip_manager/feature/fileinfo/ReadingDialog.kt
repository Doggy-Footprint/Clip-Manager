package com.doggy.clip_manager.feature.fileinfo

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

private const val SHOWN_AFTER_MS = 300L

@Composable
internal fun ReadingDialog(progress: ReadProgress, onCancel: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SHOWN_AFTER_MS)
        shown = true
    }
    if (!shown) return
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.feature_file_info_reading, progress.done, progress.total)) },
        text = { LinearProgressIndicator(progress = { progress.done.toFloat() / progress.total }, Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.feature_file_info_cancel)) } },
    )
}
