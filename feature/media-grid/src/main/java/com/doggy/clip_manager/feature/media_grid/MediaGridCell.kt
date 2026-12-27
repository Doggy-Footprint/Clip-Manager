package com.doggy.clip_manager.feature.media_grid

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.operation.SelectionMark
import com.doggy.clip_manager.core.ui.formatTime
import kotlin.math.roundToInt

private const val HEART_BACKDROP_ALPHA = 0.6f
private const val PERCENT = 100
private const val MILLIS_PER_SECOND = 1_000L
private const val DATE_FLAGS = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_NUMERIC_DATE

private val CardLayout.cellShape: Shape
    @Composable get() = when (this) {
        CardLayout.GRID -> MaterialTheme.shapes.large
        CardLayout.LIST -> MaterialTheme.shapes.medium
    }

private val CardLayout.pictureShape: Shape
    @Composable get() = when (this) {
        CardLayout.GRID -> MaterialTheme.shapes.medium
        CardLayout.LIST -> MaterialTheme.shapes.small
    }

private val CardLayout.markMargin: Dp
    @Composable get() = when (this) {
        CardLayout.GRID -> dimensionResource(R.dimen.feature_media_grid_cell_gap)
        CardLayout.LIST -> dimensionResource(R.dimen.feature_media_grid_row_gap)
    }

@Composable
internal fun MediaGridCell(
    card: MediaCard,
    parts: CardParts,
    layout: CardLayout,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFavorite: (() -> Unit)?,
    marked: Boolean? = null,
    played: Played? = null,
) {
    val title = cardTitle(card)
    val behavior = Modifier
        .fillMaxWidth()
        .clip(layout.cellShape)
        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .semantics { if (selected) this.selected = true }
        .padding(dimensionResource(R.dimen.feature_media_grid_cell_inset))
    val corner: @Composable (Modifier) -> Unit = { modifier ->
        when {
            marked != null -> SelectionMark(marked, modifier.padding(layout.markMargin))
            onFavorite != null -> FavoriteButton(card, title, onFavorite, modifier)
        }
    }
    when (layout) {
        CardLayout.GRID -> CardTile(card, title, parts, played, corner, behavior)
        CardLayout.LIST -> CardRow(card, title, parts, played, corner, behavior)
    }
}

@Composable
private fun CardTile(
    card: MediaCard,
    title: String,
    parts: CardParts,
    played: Played?,
    corner: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        if (parts.thumbnail) {
            Box {
                PlayedPicture(card, title, played, CardLayout.GRID, Modifier.fillMaxWidth().aspectRatio(1f))
                corner(Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.height(dimensionResource(R.dimen.feature_media_grid_picture_gap)))
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = dimensionResource(R.dimen.feature_media_grid_touch_target)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KindIcon(card, title, parts)
                Spacer(Modifier.weight(1f))
                corner(Modifier)
            }
        }
        val textInset = dimensionResource(R.dimen.feature_media_grid_cell_inset)
        Column(Modifier.padding(start = textInset, end = textInset, bottom = textInset)) {
            if (parts.name) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (card.otherFiles > 0) 1 else 2,
                    overflow = if (card.otherFiles > 0) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
                )
            }
            CardDetails(card, parts)
        }
    }
}

@Composable
private fun CardRow(
    card: MediaCard,
    title: String,
    parts: CardParts,
    played: Played?,
    corner: @Composable (Modifier) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier.heightIn(min = dimensionResource(R.dimen.feature_media_grid_touch_target)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_row_gap)),
    ) {
        if (parts.thumbnail) {
            PlayedPicture(card, title, played, CardLayout.LIST, Modifier.size(dimensionResource(R.dimen.feature_media_grid_row_image_size)))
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
            CardDetails(card, parts, more = listOfNotNull(cardDate(card), card.entry.artist ?: card.entry.folderNames.lastOrNull()))
        }
        corner(Modifier)
    }
}

@Composable
internal fun PlayedPicture(card: MediaCard, title: String, played: Played?, layout: CardLayout, modifier: Modifier) {
    Box(modifier.clip(layout.pictureShape)) {
        CardImage(card, title, Modifier.fillMaxSize())
        if (played != null) PlayedBar(played, Modifier.align(Alignment.BottomStart))
    }
}

@Composable
private fun PlayedBar(played: Played, modifier: Modifier) {
    val description = stringResource(R.string.feature_media_grid_played, (played.fraction * PERCENT).roundToInt())
    Box(
        modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.feature_media_grid_played_height))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = HEART_BACKDROP_ALPHA))
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(played.fraction).background(MaterialTheme.colorScheme.primary))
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
private fun CardDetails(card: MediaCard, parts: CardParts, more: List<String> = emptyList()) {
    val length = card.lengthMs?.let { formatTime(it) }
    val size = if (parts.size && card.sizeBytes > 0) Formatter.formatShortFileSize(LocalContext.current, card.sizeBytes) else null
    val measures = listOfNotNull(length, size) + more
    if (measures.isNotEmpty()) DetailText(measures.joinToString(" · "))
    if (card.tags.isNotEmpty()) {
        DetailLine(ClipIcons.Tag, R.string.feature_media_grid_filter_tags, card.tags.map { labelText(it.name, it.gender) })
    }
    if (card.actors.isNotEmpty()) DetailLine(Icons.Rounded.Person, R.string.feature_media_grid_filter_actors, card.actors.map { it.name })
}

@Composable
private fun cardDate(card: MediaCard): String? {
    if (card.modifiedSeconds <= 0) return null
    return DateUtils.formatDateTime(LocalContext.current, card.modifiedSeconds * MILLIS_PER_SECOND, DATE_FLAGS)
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
        fontWeight = FontWeight.Normal,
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
