package com.doggy.clip_manager.feature.videoplayer

import androidx.annotation.DimenRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

internal enum class SubtitlePlacement(@param:DimenRes val sideInset: Int, @param:DimenRes val topInset: Int, @param:DimenRes val bottomInset: Int) {
    ABOVE_CONTROLS(
        R.dimen.feature_video_player_subtitle_padding_horizontal,
        R.dimen.feature_video_player_subtitle_top_below_controls,
        R.dimen.feature_video_player_subtitle_bottom_above_controls,
    ),
    ABOVE_AB_REPEAT(
        R.dimen.feature_video_player_subtitle_padding_horizontal,
        R.dimen.feature_video_player_subtitle_top_below_controls,
        R.dimen.feature_video_player_subtitle_bottom_above_ab_repeat,
    ),
    BOTTOM(
        R.dimen.feature_video_player_subtitle_padding_horizontal,
        R.dimen.feature_video_player_subtitle_top,
        R.dimen.feature_video_player_subtitle_bottom,
    ),
    PICTURE_IN_PICTURE(
        R.dimen.feature_video_player_subtitle_inset_picture_in_picture,
        R.dimen.feature_video_player_subtitle_inset_picture_in_picture,
        R.dimen.feature_video_player_subtitle_inset_picture_in_picture,
    ),
}

@Composable
internal fun SubtitleText(
    text: String,
    look: SubtitleLook,
    placement: SubtitlePlacement,
    paneHeight: Dp,
    onLight: Boolean,
    modifier: Modifier = Modifier,
) {
    val inPictureInPicture = placement == SubtitlePlacement.PICTURE_IN_PICTURE
    val chosen = if (inPictureInPicture) 0.dp else dimensionResource(SubtitlePlacement.BOTTOM.bottomInset) + paneHeight * look.height.raise
    val bottom = maxOf(dimensionResource(placement.bottomInset), chosen)
    val half = (paneHeight - bottom).coerceAtLeast(0.dp) / 2
    SubtitleLine(
        text = text,
        style = if (inPictureInPicture) MaterialTheme.typography.bodySmall else subtitleStyle(look.size),
        color = look.color,
        boxed = look.background || onLight,
        modifier = modifier.padding(
            start = dimensionResource(placement.sideInset),
            top = minOf(dimensionResource(placement.topInset), half),
            end = dimensionResource(placement.sideInset),
            bottom = bottom,
        ),
    )
}

@Composable
internal fun SubtitleLine(text: String, style: TextStyle, color: SubtitleColor, boxed: Boolean, modifier: Modifier = Modifier) {
    val shadowRadius = dimensionResource(R.dimen.feature_video_player_subtitle_shadow_radius).value
    BasicText(
        text = text,
        style = style.copy(
            color = colorResource(color.color),
            textAlign = TextAlign.Center,
            lineBreak = LineBreak.Heading,
            shadow = Shadow(
                color = colorResource(R.color.feature_video_player_subtitle_shadow),
                offset = Offset(shadowRadius / 2, shadowRadius / 2),
                blurRadius = shadowRadius,
            ),
        ),
        autoSize = TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.bodySmall.fontSize, maxFontSize = style.fontSize),
        modifier = modifier.then(if (boxed) Modifier.background(colorResource(R.color.feature_video_player_scrim)) else Modifier),
    )
}

@Composable
internal fun subtitleStyle(size: SubtitleSize): TextStyle = with(MaterialTheme.typography.titleLarge) {
    copy(fontSize = fontSize * size.scale, lineHeight = (lineHeight.value / fontSize.value).em)
}
