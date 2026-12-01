package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.rememberViewerState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class AudioViewer @Inject constructor(private val sources: SourceReader) : ViewerProvider {
    override val kinds = setOf(ViewerKind.AUDIO)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        if (request is OpenRequest.File) {
            val player = rememberMediaAudioPlayer()
            val queue = remember { PlayQueue() }
            val state = rememberViewerState(request.source) { sources.localFile(request.source).absolutePath }
            ViewerFrame(state, onClose = navigator::closeOverlay, modifier = modifier) { path ->
                AudioPlayerScreen(request = request, path = path, player = player, queue = queue, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface AudioPlayerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: AudioViewer): ViewerProvider
}
