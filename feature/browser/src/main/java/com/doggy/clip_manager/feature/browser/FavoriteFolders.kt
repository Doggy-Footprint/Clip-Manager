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
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.StorageVolume
import java.io.File

data class FavoriteFolder(val dir: File, val missing: Boolean)

internal class FavoriteAction(val favorite: Boolean, val toggle: () -> Unit)

internal class FavoriteControls(
    val folders: List<FavoriteFolder> = emptyList(),
    private val paths: Set<String> = emptySet(),
    val onChange: (file: File, kind: MediaKind?, favorite: Boolean) -> Unit = { _, _, _ -> },
) {
    fun of(file: File, kind: MediaKind?): FavoriteAction = (file.path in paths).let { favorite -> FavoriteAction(favorite) { onChange(file, kind, !favorite) } }

    fun of(entry: FileEntry): FavoriteAction? = if (entry.isDirectory) of(entry.file, null) else mediaKindOf(entry.file.name)?.let { of(entry.file, it) }
}

internal class Storages(val internal: StorageVolume, val removable: List<StorageVolume>, val current: File)

@Composable
internal fun PlacesBar(
    storages: Storages?,
    favorites: List<FavoriteFolder>,
    current: File?,
    onOpen: (File) -> Unit,
    onForget: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = dimensionResource(R.dimen.feature_browser_places_padding)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_browser_places_spacing)),
    ) {
        if (storages != null) {
            StorageChip(storages.internal, Icons.Rounded.PhoneAndroid, storages.current, onOpen)
            storages.removable.forEach { StorageChip(it, Icons.Rounded.SdCard, storages.current, onOpen) }
        }
        favorites.forEach { favorite ->
            val name = favorite.dir.name
            if (favorite.missing) {
                InputChip(
                    selected = false,
                    onClick = { onForget(favorite.dir) },
                    label = { Text(name, maxLines = 1) },
                    avatar = { Icon(Icons.Rounded.FolderOff, contentDescription = null, modifier = Modifier.size(InputChipDefaults.AvatarSize)) },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.feature_browser_favorite_missing, name),
                            modifier = Modifier.size(InputChipDefaults.IconSize),
                        )
                    },
                )
            } else {
                FilterChip(
                    selected = favorite.dir == current,
                    onClick = { onOpen(favorite.dir) },
                    label = { Text(name, maxLines = 1) },
                    leadingIcon = { Icon(ClipIcons.Favorite, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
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
