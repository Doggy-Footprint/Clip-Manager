package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.R as CoreUiR
import com.doggy.clip_manager.core.ui.SizeBadge
import com.doggy.clip_manager.core.ui.ViewerTopBar

@Composable
internal fun PlayerTopBar(
    uiState: PlayerUiState,
    onBack: (() -> Unit)?,
    onAddBookmark: (positionMs: Long) -> Unit,
    onOpenBookmarks: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStartEdit: (() -> Unit)?,
    onEnterPictureInPicture: (() -> Unit)?,
    onOpenQuickMenu: () -> Unit,
) {
    val contentColor = colorResource(R.color.feature_video_player_content)
    val seekInactiveColor = colorResource(R.color.feature_video_player_seek_inactive)
    val favoriteColor = colorResource(R.color.feature_video_player_favorite)
    val iconColors = playerIconColors()
    val badges: @Composable RowScope.() -> Unit = {
        val place = uiState.groupPlace
        if (place == null) {
            uiState.sizeBytes?.let { SizeBadge(bytes = it, contentColor = contentColor) }
        } else {
            val description = stringResource(R.string.feature_video_player_group_place_description, place.count, place.number)
            TitleBadge(
                text = stringResource(R.string.feature_video_player_group_place, place.number, place.count),
                color = contentColor,
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
        if (uiState.speed != NORMAL_SPEED) TitleBadge(speedLabel(uiState.speed), contentColor)
    }
    val actions: @Composable RowScope.() -> Unit = {
        BookmarkButton(
            enabled = uiState.metadataEnabled,
            color = if (uiState.metadataEnabled) contentColor else seekInactiveColor,
            onClick = { onAddBookmark(uiState.positionMs) },
            onLongClick = onOpenBookmarks,
        )
        IconButton(
            onClick = onToggleFavorite,
            enabled = uiState.metadataEnabled,
            colors = iconColors,
            modifier = Modifier.semantics { selected = uiState.isFavorite },
        ) {
            Icon(
                imageVector = if (uiState.isFavorite) ClipIcons.Favorite else ClipIcons.FavoriteBorder,
                contentDescription = stringResource(R.string.feature_video_player_favorite),
                tint = if (uiState.isFavorite) favoriteColor else LocalContentColor.current,
            )
        }
        if (onStartEdit != null) {
            IconButton(onClick = onStartEdit, enabled = uiState.opened, colors = iconColors) {
                Icon(ClipIcons.Edit, stringResource(R.string.feature_video_player_edit))
            }
        }
        if (onEnterPictureInPicture != null) {
            IconButton(onClick = onEnterPictureInPicture, enabled = uiState.opened, colors = iconColors) {
                Icon(Icons.Rounded.PictureInPictureAlt, stringResource(R.string.feature_video_player_picture_in_picture))
            }
        }
        IconButton(onClick = onOpenQuickMenu, colors = iconColors) {
            Icon(ClipIcons.MoreVert, stringResource(R.string.feature_video_player_quick_menu))
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(barBrush(uiState.background, darkestAtTop = true))
            .padding(
                horizontal = dimensionResource(R.dimen.feature_video_player_overlay_padding_horizontal),
                vertical = dimensionResource(R.dimen.feature_video_player_overlay_padding_vertical),
            ),
    ) {
        val oneLine = maxWidth >= dimensionResource(R.dimen.feature_video_player_top_bar_one_line_min_width)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack, colors = iconColors) {
                        Icon(ClipIcons.ArrowBack, stringResource(CoreUiR.string.core_ui_viewer_close))
                    }
                }
                ViewerTopBar(
                    title = uiState.title,
                    contentColor = contentColor,
                    badges = badges,
                    actions = { if (oneLine) actions() },
                    modifier = Modifier.weight(1f),
                )
            }
            if (!oneLine) {
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

@Composable
private fun TitleBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        modifier = modifier
            .background(
                MaterialTheme.colorScheme.secondaryContainer,
                RoundedCornerShape(dimensionResource(CoreUiR.dimen.core_ui_size_badge_corner_radius)),
            )
            .padding(
                horizontal = dimensionResource(CoreUiR.dimen.core_ui_size_badge_padding_horizontal),
                vertical = dimensionResource(CoreUiR.dimen.core_ui_size_badge_padding_vertical),
            ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookmarkButton(
    enabled: Boolean,
    color: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(dimensionResource(R.dimen.feature_video_player_action_button_size))
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(R.string.feature_video_player_bookmark_add),
                onLongClickLabel = stringResource(R.string.feature_video_player_bookmark_open_list),
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Icon(
            imageVector = ClipIcons.Bookmark,
            contentDescription = stringResource(R.string.feature_video_player_bookmark_add),
            tint = color,
            modifier = Modifier.size(dimensionResource(R.dimen.feature_video_player_action_icon_size)),
        )
    }
}
