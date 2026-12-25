package com.doggy.clip_manager.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import com.doggy.clip_manager.core.designsystem.R
import com.doggy.clip_manager.core.model.ViewerBackground

@Composable
fun ViewerBackground.color(): Color = colorResource(
    when (this) {
        ViewerBackground.DARK_CHARCOAL -> R.color.clip_viewer_dark_charcoal
        ViewerBackground.MEDIUM_GRAY -> R.color.clip_viewer_medium_gray
        ViewerBackground.WARM_SEPIA -> R.color.clip_viewer_warm_sepia
        ViewerBackground.COOL_SLATE -> R.color.clip_viewer_cool_slate
        ViewerBackground.SOFT_LIGHT -> R.color.clip_viewer_soft_light
        ViewerBackground.PURE_BLACK -> R.color.clip_viewer_pure_black
    },
)
