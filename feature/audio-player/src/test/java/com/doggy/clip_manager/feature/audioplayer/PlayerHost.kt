package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.model.ViewerKind
import java.util.Optional

internal fun AudioTestBed.viewer(playback: AudioPlayback) = AudioViewer(playback, covers, voices, library, floating, Optional.empty())

@Composable
internal fun PlayerHost(navigator: FakeNavigator, viewer: AudioViewer, miniPlayer: MiniPlayer? = null) {
    ClipTheme(dynamicColor = false) {
        CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
            Box(Modifier.fillMaxSize()) {
                navigator.openState.current?.takeIf { it.kind == ViewerKind.AUDIO }?.let { viewer.Content(it, Modifier) }
                miniPlayer?.Content()
            }
        }
    }
}
