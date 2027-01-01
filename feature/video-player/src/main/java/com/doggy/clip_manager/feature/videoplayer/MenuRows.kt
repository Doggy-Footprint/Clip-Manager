package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

internal class FileMenu(
    val onEditInfo: (() -> Unit)? = null,
    val onRename: (() -> Unit)? = null,
    val onMerge: (() -> Unit)? = null,
    val onChangeCover: (() -> Unit)? = null,
    val onSaveScene: (() -> Unit)? = null,
    val onSaveSound: (() -> Unit)? = null,
)

@Composable
internal fun FileMenuRows(menu: FileMenu, groupPlace: GroupPlace?, onOpenAbRepeat: () -> Unit, onDismiss: () -> Unit) {
    fun closingWith(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    menu.onEditInfo?.let { MenuRow(ClipIcons.TagOutlined, stringResource(R.string.feature_video_player_file_info), closingWith(it)) }
    menu.onRename?.let { MenuRow(Icons.Rounded.DriveFileRenameOutline, stringResource(R.string.feature_video_player_rename), closingWith(it)) }
    menu.onMerge?.let { onMerge ->
        val summary = if (groupPlace == null) {
            stringResource(R.string.feature_video_player_merge_summary)
        } else {
            stringResource(R.string.feature_video_player_merge_summary_grouped, groupPlace.count)
        }
        MenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.feature_video_player_merge_title), closingWith(onMerge), summary)
    }
    menu.onChangeCover?.let {
        MenuRow(
            Icons.Rounded.Image,
            stringResource(R.string.feature_video_player_cover_title),
            closingWith(it),
            stringResource(R.string.feature_video_player_cover_summary),
        )
    }
    menu.onSaveScene?.let {
        MenuRow(
            Icons.Rounded.PhotoCamera,
            stringResource(R.string.feature_video_player_export_scene),
            closingWith(it),
            stringResource(R.string.feature_video_player_export_scene_summary),
        )
    }
    menu.onSaveSound?.let {
        MenuRow(
            Icons.Rounded.MusicNote,
            stringResource(R.string.feature_video_player_export_mp3),
            closingWith(it),
            stringResource(R.string.feature_video_player_export_mp3_summary),
        )
    }
    MenuRow(
        Icons.Rounded.Repeat,
        stringResource(R.string.feature_video_player_ab_title),
        closingWith(onOpenAbRepeat),
        stringResource(R.string.feature_video_player_ab_summary),
    )
}

@Composable
internal fun MenuRow(icon: ImageVector, title: String, onClick: () -> Unit, summary: String? = null) {
    val spoken = listOfNotNull(title, summary).joinToString("\n")
    MenuRowLayout(Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken }) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(dimensionResource(R.dimen.feature_video_player_quick_menu_padding)))
        MenuRowText(title, summary, Modifier.weight(1f))
    }
}

@Composable
internal fun SwitchRow(title: String, summary: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    MenuRowLayout(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)) {
        MenuRowText(title, summary, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun MenuRowLayout(behavior: Modifier, content: @Composable RowScope.() -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(behavior)
            .heightIn(min = dimensionResource(R.dimen.feature_video_player_action_button_size))
            .padding(horizontal = padding, vertical = padding / 4),
        content = content,
    )
}

@Composable
private fun MenuRowText(title: String, summary: String?, modifier: Modifier) {
    Column(modifier) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        if (summary != null) {
            Text(text = summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
