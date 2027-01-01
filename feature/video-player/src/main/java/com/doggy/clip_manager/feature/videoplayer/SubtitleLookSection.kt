package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource

@Composable
internal fun SubtitleLookSection(look: SubtitleLook, onChange: (SubtitleLook.() -> SubtitleLook) -> Unit) {
    SubtitlePreview(look)
    SettingTitle(R.string.feature_video_player_subtitle_size_title)
    ChoiceChips(SubtitleSize.entries, look.size, label = { stringResource(it.label) }) { size -> onChange { copy(size = size) } }
    SettingTitle(R.string.feature_video_player_subtitle_color_title)
    ChoiceChips(
        options = SubtitleColor.entries,
        selected = look.color,
        label = { stringResource(it.label) },
        leadingIcon = { ColorSample(it) },
    ) { color -> onChange { copy(color = color) } }
    SettingTitle(R.string.feature_video_player_subtitle_height_title)
    ChoiceChips(SubtitleHeight.entries, look.height, label = { stringResource(it.label) }) { height -> onChange { copy(height = height) } }
    SwitchRow(
        title = stringResource(R.string.feature_video_player_subtitle_background),
        summary = stringResource(R.string.feature_video_player_subtitle_background_summary),
        checked = look.background,
        onCheckedChange = { background -> onChange { copy(background = background) } },
    )
}

@Composable
private fun SubtitlePreview(look: SubtitleLook) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(start = padding, end = padding, top = padding)
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.feature_video_player_subtitle_preview_height))
            .background(colorResource(R.color.feature_video_player_subtitle_preview)),
    ) {
        SubtitleLine(stringResource(R.string.feature_video_player_subtitle_preview), subtitleStyle(look.size), look.color, boxed = look.background)
    }
}

@Composable
private fun ColorSample(color: SubtitleColor) {
    Box(Modifier.size(dimensionResource(R.dimen.feature_video_player_subtitle_color_sample)).background(colorResource(color.color), CircleShape))
}
