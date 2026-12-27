package com.doggy.clip_manager.feature.videoplayer

import androidx.annotation.DimenRes
import androidx.compose.foundation.background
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

internal enum class SubtitlePlacement(@DimenRes val sideInset: Int, @DimenRes val bottomInset: Int) {
    ABOVE_CONTROLS(R.dimen.feature_video_player_subtitle_padding_horizontal, R.dimen.feature_video_player_subtitle_bottom_above_controls),
    ABOVE_AB_REPEAT(R.dimen.feature_video_player_subtitle_padding_horizontal, R.dimen.feature_video_player_subtitle_bottom_above_ab_repeat),
    BOTTOM(R.dimen.feature_video_player_subtitle_padding_horizontal, R.dimen.feature_video_player_subtitle_bottom),
    PICTURE_IN_PICTURE(R.dimen.feature_video_player_subtitle_inset_picture_in_picture, R.dimen.feature_video_player_subtitle_inset_picture_in_picture),
}

@Composable
internal fun SubtitleText(text: String, placement: SubtitlePlacement, onLight: Boolean, modifier: Modifier = Modifier) {
    val shadowRadius = dimensionResource(R.dimen.feature_video_player_subtitle_shadow_radius).value
    val style = if (placement == SubtitlePlacement.PICTURE_IN_PICTURE) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleLarge
    Text(
        text = text,
        textAlign = TextAlign.Center,
        color = colorResource(R.color.feature_video_player_content),
        style = style.copy(
            shadow = Shadow(
                color = colorResource(R.color.feature_video_player_subtitle_shadow),
                offset = Offset(shadowRadius / 2, shadowRadius / 2),
                blurRadius = shadowRadius,
            ),
        ),
        modifier = modifier.padding(
            start = dimensionResource(placement.sideInset),
            end = dimensionResource(placement.sideInset),
            bottom = dimensionResource(placement.bottomInset),
        ).then(if (onLight) Modifier.background(colorResource(R.color.feature_video_player_scrim)) else Modifier),
    )
}
