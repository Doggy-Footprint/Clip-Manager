package com.doggy.clip_manager.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.ui.MediaThumbnailImage

private const val HEART_BACKDROP_ALPHA = 0.8f

internal class ItemActions(
    val selected: Boolean,
    val selecting: Boolean,
    val open: Boolean,
    val onClick: () -> Unit,
    val onLongClick: () -> Unit,
    val onUnfavorite: (() -> Unit)?,
)

@Composable
private fun ItemActions.color(): Color = when {
    selected -> MaterialTheme.colorScheme.secondaryContainer
    open -> MaterialTheme.colorScheme.surfaceVariant
    else -> Color.Transparent
}

private fun Modifier.itemGestures(actions: ItemActions): Modifier =
    combinedClickable(onClick = actions.onClick, onLongClick = actions.onLongClick)
        .semantics { if (actions.selected) selected = true }

@Composable
internal fun FavoriteTile(item: FavoriteItem, actions: ItemActions) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.large)
            .background(actions.color())
            .itemGestures(actions)
            .padding(dimensionResource(R.dimen.feature_favorites_tile_padding)),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Picture(item, Modifier.fillMaxSize(), iconSize = dimensionResource(R.dimen.feature_favorites_tile_icon_size))
            actions.onUnfavorite?.let {
                CornerHeart(item, onClick = it, modifier = Modifier.align(Alignment.TopEnd))
            }
            if (actions.selecting) {
                SelectionMark(actions.selected, Modifier.align(Alignment.TopEnd).padding(dimensionResource(R.dimen.feature_favorites_corner_heart_gap)))
            }
        }
        val namePadding = dimensionResource(R.dimen.feature_favorites_tile_name_padding)
        Text(
            item.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = namePadding, end = namePadding, bottom = namePadding),
        )
    }
}

@Composable
internal fun FavoriteRow(item: FavoriteItem, actions: ItemActions) {
    val pictureSize = dimensionResource(R.dimen.feature_favorites_row_picture_size)
    ListItem(
        headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
        supportingContent = if (item.location.isEmpty()) null else {
            { Text(item.location, maxLines = 1, overflow = TextOverflow.StartEllipsis) }
        },
        leadingContent = {
            Box(
                Modifier
                    .size(pictureSize)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Picture(item, Modifier.fillMaxSize(), iconSize = Dp.Unspecified)
            }
        },
        trailingContent = when {
            actions.selecting -> { { SelectionMark(actions.selected) } }
            actions.onUnfavorite != null -> { { IconButton(onClick = actions.onUnfavorite) { HeartIcon(item) } } }
            else -> null
        },
        colors = ListItemDefaults.colors(containerColor = actions.color()),
        modifier = Modifier.clip(MaterialTheme.shapes.medium).itemGestures(actions),
    )
}

@Composable
private fun Picture(item: FavoriteItem, modifier: Modifier, iconSize: Dp) {
    val icon = @Composable {
        Icon(item.section.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(iconSize))
    }
    val thumbnail = (item as? FavoriteItem.Media)?.thumbnail
    if (thumbnail == null) icon() else MediaThumbnailImage(thumbnail, contentDescription = null, fallback = icon, modifier = modifier)
}

@Composable
private fun CornerHeart(item: FavoriteItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val gap = dimensionResource(R.dimen.feature_favorites_corner_heart_gap)
    Box(
        modifier
            .size(dimensionResource(R.dimen.feature_favorites_corner_heart_touch_size))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(gap),
        contentAlignment = Alignment.TopEnd,
    ) {
        HeartIcon(
            item,
            Modifier
                .size(dimensionResource(R.dimen.feature_favorites_corner_heart_size))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = HEART_BACKDROP_ALPHA), CircleShape)
                .padding(gap),
        )
    }
}

@Composable
private fun HeartIcon(item: FavoriteItem, modifier: Modifier = Modifier) {
    Icon(
        ClipIcons.Favorite,
        contentDescription = stringResource(R.string.feature_favorites_remove, item.name),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}
