package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File

@Composable
internal fun FolderPicker(volumes: List<StorageVolume>, foldersIn: suspend (File) -> List<File>, onPick: (File) -> Unit, onDismiss: () -> Unit) {
    var openPath by rememberSaveable { mutableStateOf(volumes.singleOrNull()?.root?.path) }
    val open = openPath?.let(::File)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_audio_player_voice_folders_add)) },
        text = {
            Column {
                Text(
                    open?.let(volumes::locationOf) ?: stringResource(R.string.feature_audio_player_folder_volumes),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
                Box(Modifier.fillMaxWidth().height(320.dp)) {
                    if (open == null) {
                        FolderRows(volumes.map { it.root }, volumes, onUp = null) { openPath = it.path }
                    } else {
                        FoldersInside(open, volumes, foldersIn) { openPath = it?.path }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { open?.let(onPick) }, enabled = open != null) { Text(stringResource(R.string.feature_audio_player_folder_pick)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_audio_player_cancel)) } },
    )
}

@Composable
private fun FoldersInside(open: File, volumes: List<StorageVolume>, foldersIn: suspend (File) -> List<File>, onOpen: (File?) -> Unit) {
    val folders by produceState<List<File>?>(null, open) {
        value = null
        value = foldersIn(open)
    }
    val atTop = volumes.any { it.root == open }
    val onUp = { onOpen(open.parentFile.takeIf { !atTop }) }.takeIf { !atTop || volumes.size > 1 }
    val shown = folders
    if (shown == null) {
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        FolderRows(shown, volumes, onUp, onOpen)
    }
}

@Composable
private fun FolderRows(folders: List<File>, volumes: List<StorageVolume>, onUp: (() -> Unit)?, onOpen: (File) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth()) {
        if (onUp != null) item { FolderRow(ClipIcons.FolderOpen, stringResource(R.string.feature_audio_player_folder_up), onUp) }
        items(folders, key = { it.path }) { folder -> FolderRow(ClipIcons.Folder, volumes.nameOf(folder)) { onOpen(folder) } }
        if (folders.isEmpty()) item { Text(stringResource(R.string.feature_audio_player_folder_empty), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun FolderRow(icon: ImageVector, name: String, onOpen: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOpen),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
