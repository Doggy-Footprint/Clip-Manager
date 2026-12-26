package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import com.doggy.clip_manager.core.ui.ThumbnailLoader

@Composable
internal fun EntryCell(
    entry: FileEntry,
    actions: EntryActions,
    operations: OperationViewModel?,
    thumbnailLoader: ThumbnailLoader,
) {
    val (icon, tint) = entryIcon(entry)
    Column(
        Modifier
            .background(rowColor(actions))
            .combinedClickable(
                onClick = actions.onClick,
                onLongClick = actions.onLongClick,
            )
            .selectedState(actions)
            .padding(dimensionResource(R.dimen.feature_browser_grid_cell_padding)),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            val fallback: @Composable () -> Unit = {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(dimensionResource(R.dimen.feature_browser_grid_icon_size)).testTag("entryIcon"),
                )
            }
            if (hasThumbnail(entry)) {
                MediaThumbnailImage(
                    file = entry.file,
                    contentDescription = entry.file.name,
                    fallback = fallback,
                    loader = thumbnailLoader,
                    modifier = Modifier.fillMaxSize().testTag("entryThumbnail"),
                )
            } else {
                fallback()
            }
            if (actions.selecting) {
                SelectionMark(actions.selected, Modifier.align(Alignment.TopEnd).padding(dimensionResource(R.dimen.feature_browser_mark_padding)))
            }
        }
        Row {
            Text(
                entry.file.name,
                style = MaterialTheme.typography.bodySmall,
                color = nameColor(actions.playing),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = dimensionResource(R.dimen.feature_browser_grid_name_padding)),
            )
            if (actions.favorite?.favorite == true) FavoriteMark(Modifier.padding(top = dimensionResource(R.dimen.feature_browser_grid_name_padding)))
            if (actions.playing) {
                PlayingMark(
                    Modifier
                        .padding(top = dimensionResource(R.dimen.feature_browser_grid_name_padding))
                        .size(dimensionResource(R.dimen.feature_browser_playing_mark_size)),
                )
            }
            if (operations != null) EntryMenuButton(entry, actions, operations)
        }
    }
}
