package com.doggy.clip_manager.feature.videoplayer

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import kotlinx.serialization.Serializable

internal enum class SubtitleSize(@param:StringRes val label: Int, val scale: Float) {
    SMALL(R.string.feature_video_player_subtitle_size_small, 0.75f),
    MEDIUM(R.string.feature_video_player_subtitle_size_medium, 1f),
    LARGE(R.string.feature_video_player_subtitle_size_large, 1.5f),
    EXTRA_LARGE(R.string.feature_video_player_subtitle_size_extra_large, 2f),
}

internal enum class SubtitleColor(@param:StringRes val label: Int, @param:ColorRes val color: Int) {
    WHITE(R.string.feature_video_player_subtitle_color_white, R.color.feature_video_player_content),
    YELLOW(R.string.feature_video_player_subtitle_color_yellow, R.color.feature_video_player_subtitle_yellow),
    GREEN(R.string.feature_video_player_subtitle_color_green, R.color.feature_video_player_subtitle_green),
    SKY(R.string.feature_video_player_subtitle_color_sky, R.color.feature_video_player_subtitle_sky),
}

internal enum class SubtitleHeight(@param:StringRes val label: Int, val raise: Float) {
    LOW(R.string.feature_video_player_subtitle_height_low, 0f),
    RAISED(R.string.feature_video_player_subtitle_height_raised, 0.12f),
    HIGH(R.string.feature_video_player_subtitle_height_high, 0.24f),
}

@Serializable
internal data class SubtitleLook(
    val size: SubtitleSize = SubtitleSize.MEDIUM,
    val color: SubtitleColor = SubtitleColor.WHITE,
    val background: Boolean = false,
    val height: SubtitleHeight = SubtitleHeight.LOW,
)
