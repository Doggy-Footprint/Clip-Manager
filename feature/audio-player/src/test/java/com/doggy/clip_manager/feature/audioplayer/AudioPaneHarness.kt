package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme

internal class RecordingControls : AudioControls {
    var toggles = 0
    val seeks = mutableListOf<Long>()

    override fun toggle() {
        toggles++
    }

    override fun seekTo(positionMs: Long) {
        seeks += positionMs
    }
}

internal val pausedPane = AudioPaneState(
    fileName = "02_second_tone.mp3",
    tags = AudioTags(),
    playback = PlaybackState.Paused(185_000),
    positionMs = 65_000,
)

internal fun AndroidComposeTestRule<*, ComponentActivity>.setPane(state: AudioPaneState, controls: AudioControls = RecordingControls()) {
    setContent {
        ClipTheme(dynamicColor = false) {
            Surface { AudioPlayerPane(state, controls) }
        }
    }
}
