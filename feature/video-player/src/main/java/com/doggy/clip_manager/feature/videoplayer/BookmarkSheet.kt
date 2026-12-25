package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.ui.formatTime

internal class BookmarkActions(
    val onAdd: (positionMs: Long, name: String) -> Unit = { _, _ -> },
    val onRename: (id: Long, name: String) -> Unit = { _, _ -> },
    val onRemove: (id: Long) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarkSheet(
    bookmarks: List<Bookmark>,
    positionMs: Long,
    actions: BookmarkActions,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val itemPadding = dimensionResource(R.dimen.feature_video_player_bookmark_sheet_item_padding)
    var renaming by remember { mutableStateOf<Bookmark?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            text = stringResource(R.string.feature_video_player_bookmark_list_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = itemPadding),
        )
        AddBookmarkRow(positionMs, actions.onAdd)
        if (bookmarks.isEmpty()) {
            Text(
                text = stringResource(R.string.feature_video_player_bookmark_empty),
                modifier = Modifier.padding(itemPadding),
            )
        }
        LazyColumn {
            items(bookmarks, key = { it.id }) { bookmark ->
                BookmarkRow(
                    bookmark,
                    onSeek = {
                        onSeek(bookmark.position)
                        onDismiss()
                    },
                    onRename = { renaming = bookmark },
                    onRemove = { actions.onRemove(bookmark.id) },
                )
            }
        }
    }
    renaming?.let { bookmark ->
        val name = bookmark.name.orEmpty()
        NameDialog(
            title = stringResource(R.string.feature_video_player_bookmark_rename),
            initial = TextFieldValue(name, TextRange(name.length)),
            keyboard = KeyboardOptions.Default,
            hint = stringResource(R.string.feature_video_player_bookmark_unnamed_hint, formatTime(bookmark.position)),
            onSubmit = { input ->
                actions.onRename(bookmark.id, input)
                null
            },
            onDismiss = { renaming = null },
        )
    }
}

@Composable
private fun AddBookmarkRow(positionMs: Long, onAdd: (positionMs: Long, name: String) -> Unit) {
    val itemPadding = dimensionResource(R.dimen.feature_video_player_bookmark_sheet_item_padding)
    var note by remember { mutableStateOf("") }
    var noteStartedAtMs by remember { mutableStateOf<Long?>(null) }
    val addAtMs = noteStartedAtMs ?: positionMs
    fun write(text: String) {
        noteStartedAtMs = if (text.isEmpty()) null else addAtMs
        note = text
    }
    fun add() {
        onAdd(addAtMs, note)
        write("")
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(itemPadding / 2),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = itemPadding, vertical = itemPadding / 2),
    ) {
        OutlinedTextField(
            value = note,
            onValueChange = ::write,
            singleLine = true,
            label = { Text(stringResource(R.string.feature_video_player_bookmark_note)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            modifier = Modifier.weight(1f).testTag("bookmarkNote"),
        )
        Button(onClick = ::add) { Text(stringResource(R.string.feature_video_player_bookmark_add_at, formatTime(addAtMs))) }
    }
}

@Composable
private fun BookmarkRow(bookmark: Bookmark, onSeek: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit) {
    val time = formatTime(bookmark.position)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSeek)
            .padding(start = dimensionResource(R.dimen.feature_video_player_bookmark_sheet_item_padding)),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = bookmark.name ?: time, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (bookmark.name != null) {
                Text(text = time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onRename) {
            Icon(ClipIcons.Edit, stringResource(R.string.feature_video_player_bookmark_rename))
        }
        IconButton(onClick = onRemove) {
            Icon(ClipIcons.Trash, stringResource(R.string.feature_video_player_bookmark_delete))
        }
    }
}
