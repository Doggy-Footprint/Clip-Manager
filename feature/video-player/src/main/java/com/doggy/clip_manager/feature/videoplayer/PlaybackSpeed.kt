package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

internal const val NORMAL_SPEED = 1f

internal val PLAYBACK_SPEEDS = listOf(0.25f, 0.5f, 0.75f, NORMAL_SPEED, 1.25f, 1.5f, 1.75f, 2f)

internal fun speedNumber(speed: Float): String {
    val trimmed = String.format(Locale.ROOT, "%.2f", speed).trimEnd('0')
    return if (trimmed.endsWith('.')) "${trimmed}0" else trimmed
}

@Composable
internal fun speedLabel(speed: Float): String = stringResource(R.string.feature_video_player_speed_value, speedNumber(speed))

@Singleton
internal class PlaybackSpeedSession @Inject constructor() {
    var speed: Float by mutableFloatStateOf(NORMAL_SPEED)
}
