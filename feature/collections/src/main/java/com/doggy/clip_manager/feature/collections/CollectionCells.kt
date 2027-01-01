package com.doggy.clip_manager.feature.collections

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.ui.MediaThumbnailImage

private const val DATE_FLAGS = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_NUMERIC_DATE

private val picturedKinds = setOf(ViewerKind.VIDEO, ViewerKind.IMAGE, ViewerKind.CBZ)

internal class FileActions(
    val selected: Boolean,
    val selecting: Boolean,
    val open: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onOpenFolder: () -> Unit,
)

private val CollectedFile.icon: ImageVector
    get() = when (kind) {
        ViewerKind.VIDEO -> ClipIcons.Video
        ViewerKind.AUDIO -> ClipIcons.Audio
        ViewerKind.IMAGE -> ClipIcons.Image
        ViewerKind.PDF -> Icons.Rounded.PictureAsPdf
        ViewerKind.CBZ -> Icons.AutoMirrored.Rounded.MenuBook
        ViewerKind.TEXT, ViewerKind.UNSUPPORTED -> if (isArchive) Icons.Rounded.FolderZip else ClipIcons.File
    }

@Composable
private fun FileActions.color(): Color = when {
    selected -> MaterialTheme.colorScheme.secondaryContainer
    open -> MaterialTheme.colorScheme.surfaceVariant
    else -> Color.Transparent
}

private fun Modifier.fileGestures(actions: FileActions): Modifier =
    combinedClickable(onClick = actions.onClick, onLongClick = actions.onLongClick)
        .semantics { if (actions.selected) selected = true }

@Composable
internal fun FileTile(file: CollectedFile, actions: FileActions) {
    val gap = dimensionResource(R.dimen.feature_collections_tile_padding)
    Column(
        Modifier
            .clip(MaterialTheme.shapes.large)
            .background(actions.color())
            .fileGestures(actions)
            .padding(gap),
    ) {
        Box {
            Picture(file, Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium), iconSize = dimensionResource(R.dimen.feature_collections_tile_icon_size))
            if (actions.selecting) SelectionMark(actions.selected, Modifier.align(Alignment.TopEnd).padding(gap))
        }
        Text(
            file.file.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = gap, end = gap, bottom = gap),
        )
    }
}

@Composable
internal fun FileRow(file: CollectedFile, actions: FileActions) {
    ListItem(
        headlineContent = { Text(file.file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
        supportingContent = {
            Column {
                if (file.location.isNotEmpty()) Text(file.location, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                SizeAndDate(file)
            }
        },
        leadingContent = {
            Picture(file, Modifier.size(dimensionResource(R.dimen.feature_collections_row_picture_size)).clip(MaterialTheme.shapes.small), iconSize = Dp.Unspecified)
        },
        trailingContent = {
            if (actions.selecting) {
                SelectionMark(actions.selected)
            } else {
                IconButton(onClick = actions.onOpenFolder) {
                    Icon(ClipIcons.FolderOpen, contentDescription = stringResource(R.string.feature_collections_open_folder, file.file.name))
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = actions.color()),
        modifier = Modifier.clip(MaterialTheme.shapes.medium).fileGestures(actions),
    )
}

@Composable
private fun SizeAndDate(file: CollectedFile) {
    val context = LocalContext.current
    val style = MaterialTheme.typography.bodySmall
    FlowRow(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_collections_detail_spacing))) {
        Text(Formatter.formatShortFileSize(context, file.sizeBytes), style = style)
        Text(DateUtils.formatDateTime(context, file.modifiedMillis, DATE_FLAGS), style = style)
    }
}

@Composable
private fun Picture(file: CollectedFile, modifier: Modifier, iconSize: Dp) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        val icon = @Composable {
            Icon(file.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(iconSize))
        }
        if (file.kind in picturedKinds) MediaThumbnailImage(file.file, contentDescription = null, fallback = icon, modifier = Modifier.fillMaxSize()) else icon()
    }
}
