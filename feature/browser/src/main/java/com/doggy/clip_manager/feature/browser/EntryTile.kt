package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import com.doggy.clip_manager.core.ui.isImageFileName

private class TileLook(val icon: ImageVector, val tint: Color, val container: Color)

@Composable
private fun tileLook(entry: FileEntry): TileLook {
    val colors = MaterialTheme.colorScheme
    if (entry.isDirectory) return TileLook(ClipIcons.Folder, colors.onPrimaryContainer, colors.primaryContainer)
    val (icon, tint) = when {
        entry.isVideo -> ClipIcons.Video to colors.secondary
        isArchiveName(entry.file.name) -> Icons.Rounded.FolderZip to colors.tertiary
        else -> when (ViewerKind.of(entry.file.name)) {
            ViewerKind.AUDIO -> ClipIcons.Audio to colors.secondary
            ViewerKind.IMAGE -> ClipIcons.Image to colors.secondary
            ViewerKind.PDF -> Icons.Rounded.PictureAsPdf to colors.onSurfaceVariant
            else -> ClipIcons.File to colors.onSurfaceVariant
        }
    }
    return TileLook(icon, tint, colors.surfaceContainerHigh)
}

private fun hasThumbnail(entry: FileEntry): Boolean =
    !entry.isDirectory && (entry.isVideo || isImageFileName(entry.file.name))

@Composable
internal fun EntryTile(
    entry: FileEntry,
    thumbnailLoader: ThumbnailLoader,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    iconDescription: String? = null,
) {
    val look = tileLook(entry)
    val icon: @Composable () -> Unit = {
        Icon(look.icon, contentDescription = iconDescription, tint = look.tint, modifier = Modifier.size(iconSize).testTag("entryIcon"))
    }
    Box(modifier.clip(MaterialTheme.shapes.small).background(look.container), contentAlignment = Alignment.Center) {
        if (hasThumbnail(entry)) {
            MediaThumbnailImage(
                file = entry.file,
                contentDescription = entry.file.name,
                fallback = icon,
                loader = thumbnailLoader,
                modifier = Modifier.fillMaxSize().testTag("entryThumbnail"),
            )
        } else {
            icon()
        }
    }
}
