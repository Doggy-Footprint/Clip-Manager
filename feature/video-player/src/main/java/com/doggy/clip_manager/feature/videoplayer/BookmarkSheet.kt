package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.ui.formatTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarkSheet(
    bookmarks: List<Bookmark>,
    onSeek: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val itemPadding = dimensionResource(R.dimen.feature_video_player_bookmark_sheet_item_padding)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.feature_video_player_bookmark_list_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = itemPadding),
        )
        if (bookmarks.isEmpty()) {
            Text(
                text = stringResource(R.string.feature_video_player_bookmark_empty),
                modifier = Modifier.padding(itemPadding),
            )
        }
        LazyColumn {
            items(bookmarks, key = { it.id }) { bookmark ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSeek(bookmark.position)
                            onDismiss()
                        }
                        .padding(start = itemPadding),
                ) {
                    Text(text = formatTime(bookmark.position), modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemove(bookmark.id) }) {
                        Icon(ClipIcons.Trash, stringResource(R.string.feature_video_player_bookmark_delete))
                    }
                }
            }
        }
    }
}
