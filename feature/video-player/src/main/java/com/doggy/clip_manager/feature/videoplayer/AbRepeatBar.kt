package com.doggy.clip_manager.feature.videoplayer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.ui.formatTime

internal class AbRepeatActions(
    val onOpen: () -> Unit = {},
    val onMarkA: () -> Unit = {},
    val onMarkB: () -> Unit = {},
    val onClose: () -> Unit = {},
)

@Composable
internal fun AbRepeatBar(repeat: AbRepeat, positionMs: Long, actions: AbRepeatActions) {
    val spacing = dimensionResource(R.dimen.feature_video_player_overlay_padding_horizontal)
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.feature_video_player_ab_title),
            style = MaterialTheme.typography.labelLarge,
            color = colorResource(R.color.feature_video_player_content),
        )
        PointButton(repeat.pointA, R.string.feature_video_player_ab_mark_a, R.string.feature_video_player_ab_point_a, onClick = actions.onMarkA)
        PointButton(
            repeat.pointB, R.string.feature_video_player_ab_mark_b, R.string.feature_video_player_ab_point_b,
            enabled = repeat.canMarkB(positionMs),
            onClick = actions.onMarkB,
        )
        IconButton(onClick = actions.onClose, colors = playerIconColors()) {
            Icon(Icons.Rounded.Close, stringResource(R.string.feature_video_player_ab_close))
        }
    }
}

@Composable
private fun PointButton(pointMs: Long?, @StringRes unset: Int, @StringRes set: Int, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colorResource(R.color.feature_video_player_content),
            disabledContentColor = colorResource(R.color.feature_video_player_seek_inactive),
        ),
        modifier = Modifier.heightIn(min = dimensionResource(R.dimen.feature_video_player_action_button_size)),
    ) {
        Text(if (pointMs == null) stringResource(unset) else stringResource(set, formatTime(pointMs)))
    }
}
