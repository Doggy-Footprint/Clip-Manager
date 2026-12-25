package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

@Composable
internal fun FavoriteButton(track: String, favorite: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, enabled = enabled) {
        Icon(
            if (favorite) ClipIcons.Favorite else ClipIcons.FavoriteBorder,
            contentDescription = stringResource(
                if (favorite) R.string.feature_audio_player_favorite_remove else R.string.feature_audio_player_favorite_add,
                track,
            ),
            tint = if (favorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}
