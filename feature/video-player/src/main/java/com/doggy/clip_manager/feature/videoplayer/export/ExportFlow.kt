package com.doggy.clip_manager.feature.videoplayer.export

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.feature.videoplayer.R
import com.doggy.clip_manager.feature.videoplayer.rememberInPictureInPicture

@Composable
internal fun rememberStartExport(exports: ExportViewModel = hiltViewModel()): (ExportRequest) -> Boolean {
    val context = LocalContext.current
    return remember(exports, context) {
        { request ->
            exports.start(request).also { started ->
                if (!started) Toast.makeText(context, R.string.feature_video_player_export_busy, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
internal fun ExportFlow(exports: ExportViewModel, onFinished: (message: String) -> Unit) {
    val context = LocalContext.current
    val summary by exports.summary.collectAsStateWithLifecycle()
    LaunchedEffect(summary) {
        val finished = summary ?: return@LaunchedEffect
        onFinished(context.describe(finished))
        exports.consumeSummary()
    }
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val progress by exports.progress.collectAsStateWithLifecycle()
    val running = progress ?: return
    if (exports.inBackground || rememberInPictureInPicture()) return
    ExportProgressDialog(
        progress = running,
        onCancel = exports::cancel,
        onHide = {
            exports.continueInBackground()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
    )
}

@Composable
internal fun ExportProgressDialog(progress: ExportProgress, onCancel: () -> Unit, onHide: () -> Unit) {
    AlertDialog(
        onDismissRequest = onHide,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(progress.format.runningTitle)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_video_player_export_spacing))) {
                Text(
                    progress.name ?: stringResource(R.string.feature_video_player_export_preparing),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                if (progress.total > 1) {
                    Text(
                        stringResource(R.string.feature_video_player_export_place, progress.done + 1, progress.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onHide) { Text(stringResource(R.string.feature_video_player_export_hide)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.feature_video_player_cancel)) } },
    )
}
