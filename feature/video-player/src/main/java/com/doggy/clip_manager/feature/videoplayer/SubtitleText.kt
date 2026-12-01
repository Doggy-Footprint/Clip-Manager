package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextAlign

internal enum class Subtitles { NONE, SHOWN, HIDDEN }

@Composable
internal fun SubtitleText(text: String, controlsVisible: Boolean, modifier: Modifier = Modifier) {
    val shadowRadius = dimensionResource(R.dimen.feature_video_player_subtitle_shadow_radius).value
    Text(
        text = text,
        textAlign = TextAlign.Center,
        color = colorResource(R.color.feature_video_player_content),
        style = MaterialTheme.typography.titleLarge.copy(
            shadow = Shadow(
                color = colorResource(R.color.feature_video_player_subtitle_shadow),
                offset = Offset(shadowRadius / 2, shadowRadius / 2),
                blurRadius = shadowRadius,
            ),
        ),
        modifier = modifier.padding(
            start = dimensionResource(R.dimen.feature_video_player_subtitle_padding_horizontal),
            end = dimensionResource(R.dimen.feature_video_player_subtitle_padding_horizontal),
            bottom = dimensionResource(
                if (controlsVisible) R.dimen.feature_video_player_subtitle_bottom_above_controls else R.dimen.feature_video_player_subtitle_bottom,
            ),
        ),
    )
}
