package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.ui.formatTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarkSheet(
    bookmarks: List<Bookmark>,
    onSeek: (Long) -> Unit,
    onRename: (id: Long, note: String) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var editedId by rememberSaveable { mutableStateOf<Long?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.feature_audio_player_bookmark_list_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (bookmarks.isEmpty()) {
            Text(stringResource(R.string.feature_audio_player_bookmark_empty), modifier = Modifier.padding(16.dp))
        }
        LazyColumn {
            items(bookmarks, key = { it.id }) { bookmark ->
                BookmarkRow(
                    bookmark,
                    onClick = {
                        onSeek(bookmark.position)
                        onDismiss()
                    },
                    onEdit = { editedId = bookmark.id },
                    onRemove = { onRemove(bookmark.id) },
                )
            }
        }
    }
    bookmarks.firstOrNull { it.id == editedId }?.let { bookmark ->
        NoteDialog(
            bookmark,
            onSave = { note ->
                onRename(bookmark.id, note)
                editedId = null
            },
            onDismiss = { editedId = null },
        )
    }
}

@Composable
private fun BookmarkRow(bookmark: Bookmark, onClick: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    val time = formatTime(bookmark.position)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(start = 16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(bookmark.name ?: time, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (bookmark.name != null) {
                Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onEdit) {
            Icon(ClipIcons.Edit, contentDescription = stringResource(R.string.feature_audio_player_bookmark_edit_note))
        }
        IconButton(onClick = onRemove) {
            Icon(ClipIcons.Trash, contentDescription = stringResource(R.string.feature_audio_player_bookmark_delete))
        }
    }
}

@Composable
private fun NoteDialog(bookmark: Bookmark, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var note by rememberSaveable(bookmark.id) { mutableStateOf(bookmark.name.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(formatTime(bookmark.position)) },
        text = {
            OutlinedTextField(
                note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.feature_audio_player_bookmark_note)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(note.trim()) }) { Text(stringResource(R.string.feature_audio_player_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_audio_player_cancel)) } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}
