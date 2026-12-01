package com.doggy.clip_manager.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

data class ViewerFileActions(val onShare: () -> Unit, val onOpenWith: () -> Unit, val onDelete: () -> Unit)

val LocalViewerFileActions = compositionLocalOf<ViewerFileActions?> { null }

@Composable
internal fun ViewerFileMenu(actions: ViewerFileActions) {
    var expanded by remember { mutableStateOf(false) }
    val items = listOf(
        Triple(R.string.core_ui_viewer_share, ClipIcons.Share, actions.onShare),
        Triple(R.string.core_ui_viewer_open_with, ClipIcons.OpenWith, actions.onOpenWith),
        Triple(R.string.core_ui_viewer_delete, ClipIcons.Trash, actions.onDelete),
    )
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(ClipIcons.MoreVert, contentDescription = stringResource(R.string.core_ui_viewer_file_menu))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((label, icon, action) in items) {
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    onClick = {
                        expanded = false
                        action()
                    },
                )
            }
        }
    }
}
