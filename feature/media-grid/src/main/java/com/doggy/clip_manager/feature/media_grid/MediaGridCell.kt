package com.doggy.clip_manager.feature.media_grid

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.ui.formatTime

private const val HEART_BACKDROP_ALPHA = 0.6f

@Composable
internal fun MediaGridCell(
    card: MediaCard,
    parts: CardParts,
    layout: CardLayout,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFavorite: (() -> Unit)?,
) {
    val spacing = dimensionResource(R.dimen.feature_media_grid_image_cell_spacing)
    val title = cardTitle(card)
    val behavior = Modifier
        .fillMaxWidth()
        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .semantics { if (selected) this.selected = true }
        .padding(spacing)
    val heart: @Composable (Modifier) -> Unit = { modifier -> if (onFavorite != null) FavoriteButton(card, title, onFavorite, modifier) }
    when (layout) {
        CardLayout.GRID -> CardTile(card, title, parts, heart, behavior)
        CardLayout.LIST -> CardRow(card, title, parts, heart, behavior)
    }
}

@Composable
private fun CardTile(card: MediaCard, title: String, parts: CardParts, heart: @Composable (Modifier) -> Unit, modifier: Modifier) {
    Column(modifier) {
        if (parts.thumbnail) {
            Box {
                CardImage(card, title, Modifier.fillMaxWidth().aspectRatio(1f))
                heart(Modifier.align(Alignment.TopEnd))
            }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = dimensionResource(R.dimen.feature_media_grid_touch_target)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KindIcon(card, title, parts)
                Spacer(Modifier.weight(1f))
                heart(Modifier)
            }
        }
        if (parts.name) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = if (card.otherFiles > 0) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
            )
        }
        CardDetails(card, parts)
    }
}

@Composable
private fun CardRow(card: MediaCard, title: String, parts: CardParts, heart: @Composable (Modifier) -> Unit, modifier: Modifier) {
    Row(
        modifier.heightIn(min = dimensionResource(R.dimen.feature_media_grid_touch_target)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_row_gap)),
    ) {
        if (parts.thumbnail) {
            CardImage(card, title, Modifier.size(dimensionResource(R.dimen.feature_media_grid_row_image_size)))
        } else {
            KindIcon(card, title, parts)
        }
        Column(Modifier.weight(1f)) {
            if (parts.name) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (card.otherFiles > 0) 1 else 2,
                    overflow = if (card.otherFiles > 0) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
                )
            }
            CardDetails(card, parts)
        }
        heart(Modifier)
    }
}

@Composable
private fun KindIcon(card: MediaCard, title: String, parts: CardParts) {
    Icon(card.kind.icon(), contentDescription = title.takeUnless { parts.name }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun cardTitle(card: MediaCard): String =
    if (card.otherFiles == 0) card.name else stringResource(R.string.feature_media_grid_group_name, card.name, card.otherFiles)

@Composable
private fun CardDetails(card: MediaCard, parts: CardParts) {
    val length = card.lengthMs?.let { formatTime(it) }
    val size = if (parts.size && card.sizeBytes > 0) Formatter.formatShortFileSize(LocalContext.current, card.sizeBytes) else null
    val measures = listOfNotNull(length, size)
    if (measures.isNotEmpty()) DetailText(measures.joinToString(" · "))
    if (card.tags.isNotEmpty()) {
        DetailLine(ClipIcons.Tag, R.string.feature_media_grid_filter_tags, card.tags.map { labelText(it.name, it.gender) })
    }
    if (card.actors.isNotEmpty()) DetailLine(Icons.Rounded.Person, R.string.feature_media_grid_filter_actors, card.actors.map { it.name })
}

@Composable
private fun DetailLine(icon: ImageVector, description: Int, labels: List<String>) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_detail_gap)),
    ) {
        Icon(
            icon,
            contentDescription = stringResource(description),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(dimensionResource(R.dimen.feature_media_grid_detail_icon_size)),
        )
        DetailText(labels.joinToString(", "))
    }
}

@Composable
private fun DetailText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

internal fun labelText(name: String, gender: TagGender): String = when (gender) {
    TagGender.NONE -> name
    TagGender.FEMALE -> "♀ $name"
    TagGender.MALE -> "♂ $name"
}

@Composable
private fun FavoriteButton(card: MediaCard, title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val action = if (card.favorite) R.string.feature_media_grid_favorite_remove else R.string.feature_media_grid_favorite_add
    IconButton(onClick = onClick, modifier = modifier.size(dimensionResource(R.dimen.feature_media_grid_touch_target))) {
        Icon(
            if (card.favorite) ClipIcons.Favorite else ClipIcons.FavoriteBorder,
            contentDescription = stringResource(action, title),
            tint = if (card.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface.copy(alpha = HEART_BACKDROP_ALPHA), CircleShape)
                .padding(dimensionResource(R.dimen.feature_media_grid_heart_padding))
                .size(dimensionResource(R.dimen.feature_media_grid_heart_size)),
        )
    }
}
