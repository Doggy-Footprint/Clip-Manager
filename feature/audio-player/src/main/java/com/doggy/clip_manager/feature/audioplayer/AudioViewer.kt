package com.doggy.clip_manager.feature.audioplayer

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.ViewerState
import java.util.Optional
import javax.inject.Inject

internal class AudioViewer @Inject constructor(
    private val playback: AudioPlayback,
    private val covers: TrackCovers,
    private val floating: FloatingSwitch,
    private val infoEditor: Optional<FileInfoEditor>,
) : ViewerProvider {
    override val kinds = setOf(ViewerKind.AUDIO)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        if (request !is OpenRequest.File) return
        val navigator = LocalExtensionNavigator.current
        EndWhenClosed(playback, navigator)
        ViewerFrame(
            ViewerState.Ready(request),
            onClose = navigator::closeOverlay,
            modifier = modifier,
            actions = {
                IconButton(
                    onClick = {
                        playback.minimize()
                        navigator.closeOverlay()
                        navigator.closeVideo()
                    },
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.feature_audio_player_minimize))
                }
            },
        ) {
            AudioPlayerScreen(it, playback, covers, floating, infoEditor.orElse(null), Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun EndWhenClosed(playback: AudioPlayback, navigator: ExtensionNavigator) {
    val activity = LocalActivity.current
    DisposableEffect(playback, navigator) {
        val videoBelow = navigator.openState.videoSlot
        playback.screenOpen.value = true
        onDispose {
            if (activity?.isChangingConfigurations == true) return@onDispose
            val open = navigator.openState
            val closed = playback.screenOpen.value && open.overlaySlot == null && open.videoSlot === videoBelow
            playback.screenOpen.value = false
            if (closed) playback.close()
        }
    }
}
