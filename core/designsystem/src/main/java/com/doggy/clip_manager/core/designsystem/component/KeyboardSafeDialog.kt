package com.doggy.clip_manager.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.window.DialogProperties
import com.doggy.clip_manager.core.designsystem.R

private val drawnBesideTheKeyboard = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

@Composable
fun KeyboardSafeDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        properties = drawnBesideTheKeyboard,
        modifier = Modifier
            .safeDrawingPadding()
            .padding(dimensionResource(R.dimen.clip_dialog_margin)),
    )
}
