package com.doggy.clip_manager.feature.cleanup

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import java.io.File

private const val DATE_FLAGS = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_NUMERIC_DATE

internal class CellActions(
    val selected: Boolean,
    val selecting: Boolean,
    val open: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
)

@Composable
private fun CellActions.color(): Color = when {
    selected -> MaterialTheme.colorScheme.secondaryContainer
    open -> MaterialTheme.colorScheme.surfaceVariant
    else -> Color.Transparent
}

private fun Modifier.cellGestures(actions: CellActions): Modifier =
    combinedClickable(onClick = actions.onClick, onLongClick = actions.onLongClick)
        .semantics { if (actions.selected) selected = true }

@Composable
internal fun dateText(millis: Long): String = DateUtils.formatDateTime(LocalContext.current, millis, DATE_FLAGS)

@Composable
internal fun LargeFileCell(stored: StoredFile, folder: String, compact: Boolean, actions: CellActions) {
    val size = sizeText(stored.sizeBytes)
    if (compact) {
        StripCell(stored.file, size, actions)
    } else {
        ListItem(
            headlineContent = { Text(stored.file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
            supportingContent = {
                Column {
                    Text(stringResource(R.string.feature_cleanup_size_and_date, size, dateText(stored.modifiedMillis)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (folder.isNotEmpty()) Text(folder, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                }
            },
            leadingContent = { FilePicture(stored.file) },
            trailingContent = if (actions.selecting) { { SelectionMark(actions.selected) } } else null,
            colors = ListItemDefaults.colors(containerColor = actions.color()),
            modifier = Modifier.clip(MaterialTheme.shapes.medium).cellGestures(actions),
        )
    }
}

@Composable
private fun StripCell(file: File, size: String, actions: CellActions) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(actions.color())
            .cellGestures(actions)
            .padding(dimensionResource(R.dimen.feature_cleanup_strip_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_cleanup_strip_padding)),
    ) {
        Box(Modifier.fillMaxWidth()) {
            FilePicture(file)
            if (actions.selecting) SelectionMark(actions.selected, Modifier.align(Alignment.TopEnd))
        }
        Text(file.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(size, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun FilePicture(file: File) {
    val type = StorageType.of(file.name)
    val icon = @Composable { Icon(type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    Box(
        Modifier
            .size(dimensionResource(R.dimen.feature_cleanup_row_picture_size))
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (type == StorageType.VIDEO || type == StorageType.IMAGE) {
            MediaThumbnailImage(file, contentDescription = null, fallback = icon, modifier = Modifier.fillMaxSize())
        } else {
            icon()
        }
    }
}
