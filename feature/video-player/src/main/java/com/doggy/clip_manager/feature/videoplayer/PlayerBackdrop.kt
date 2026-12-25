package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.colorResource
import com.doggy.clip_manager.core.designsystem.theme.color
import com.doggy.clip_manager.core.model.ViewerBackground

private const val LIGHT_LUMINANCE = 0.5f

@Composable
internal fun ViewerBackground.isLight(): Boolean = color().luminance() > LIGHT_LUMINANCE

@Composable
internal fun barBrush(background: ViewerBackground, darkestAtTop: Boolean): Brush {
    val scrim = colorResource(R.color.feature_video_player_scrim)
    return when {
        background.isLight() -> SolidColor(scrim)
        darkestAtTop -> Brush.verticalGradient(listOf(scrim, Color.Transparent))
        else -> Brush.verticalGradient(listOf(Color.Transparent, scrim))
    }
}
