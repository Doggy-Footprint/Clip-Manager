package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File

internal class BookmarkAction(val bookmarked: Boolean, val toggle: () -> Unit)

internal class Storages(val internal: StorageVolume, val removable: List<StorageVolume>, val current: File)

@Composable
internal fun PlacesBar(
    storages: Storages?,
    bookmarks: List<Bookmark>,
    current: File?,
    onOpen: (File) -> Unit,
    onForget: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dimensionResource(R.dimen.feature_browser_bookmarks_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_bookmarks_spacing)),
    ) {
        if (storages != null) {
            StorageChip(storages.internal, Icons.Rounded.PhoneAndroid, storages.current, onOpen)
            storages.removable.forEach { StorageChip(it, Icons.Rounded.SdCard, storages.current, onOpen) }
        }
        bookmarks.forEach { bookmark ->
            val name = bookmark.dir.name
            if (bookmark.missing) {
                InputChip(
                    selected = false,
                    onClick = { onForget(bookmark.dir) },
                    label = { Text(name, maxLines = 1) },
                    avatar = { Icon(Icons.Rounded.FolderOff, contentDescription = null, modifier = Modifier.size(InputChipDefaults.AvatarSize)) },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.feature_browser_bookmark_missing, name),
                            modifier = Modifier.size(InputChipDefaults.IconSize),
                        )
                    },
                )
            } else {
                FilterChip(
                    selected = bookmark.dir == current,
                    onClick = { onOpen(bookmark.dir) },
                    label = { Text(name, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                )
            }
        }
    }
}

@Composable
private fun StorageChip(volume: StorageVolume, icon: ImageVector, current: File, onOpen: (File) -> Unit) {
    FilterChip(
        selected = volume.root == current,
        onClick = { onOpen(volume.root) },
        label = { Text(volume.label, maxLines = 1) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
    )
}
