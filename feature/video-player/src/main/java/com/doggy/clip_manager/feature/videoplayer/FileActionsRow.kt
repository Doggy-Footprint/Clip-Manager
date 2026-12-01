package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.ViewerFileActions
import com.doggy.clip_manager.core.ui.R as CoreUiR

@Composable
internal fun FileActionsRow(actions: ViewerFileActions, onDismiss: () -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    val items = listOf(
        Triple(CoreUiR.string.core_ui_viewer_share, ClipIcons.Share, actions.onShare),
        Triple(CoreUiR.string.core_ui_viewer_open_with, ClipIcons.OpenWith, actions.onOpenWith),
        Triple(CoreUiR.string.core_ui_viewer_delete, ClipIcons.Trash, actions.onDelete),
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = padding / 2)) {
        for ((label, icon, action) in items) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button) {
                        onDismiss()
                        action()
                    }
                    .padding(vertical = padding / 2),
            ) {
                Icon(icon, contentDescription = null)
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
