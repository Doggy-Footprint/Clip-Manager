package com.doggy.clip_manager.feature.audioplayer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

internal class FloatingToggle(val on: Boolean?, val onToggle: () -> Unit)

@Composable
internal fun rememberFloatingToggle(switch: FloatingSwitch): FloatingToggle {
    if (!switch.supported) return remember { FloatingToggle(on = null, onToggle = {}) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val on by switch.on.collectAsStateWithLifecycle(false)
    var explaining by rememberSaveable { mutableStateOf(false) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (switch.allowed) scope.launch { switch.turn(on = true) }
    }
    if (explaining) {
        PermissionReason(
            onOpenSettings = {
                explaining = false
                try {
                    settings.launch(overlaySettings(context))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, R.string.feature_audio_player_floating_no_settings, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { explaining = false },
        )
    }
    return FloatingToggle(on) {
        if (on || switch.allowed) scope.launch { switch.turn(!on) } else explaining = true
    }
}

private fun overlaySettings(context: Context) =
    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))

@Composable
private fun PermissionReason(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_audio_player_floating_permission_title)) },
        text = { Text(stringResource(R.string.feature_audio_player_floating_permission_reason)) },
        confirmButton = { TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.feature_audio_player_floating_open_settings)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_audio_player_cancel)) } },
    )
}
