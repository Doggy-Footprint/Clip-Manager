package com.doggy.clip_manager.feature.mainlayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.VideoEditor
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

/**
 * Shows every kind: a video in the native player, which also shows the empty state before anything
 * opens, an image in the image viewer, and any other file in [ViewerScreen], which picks a pane by
 * the file's kind.
 */
internal class MainLayerViewer @Inject constructor(private val videoEditor: VideoEditor) : ViewerProvider {
    override val kinds = ViewerKind.entries.toSet()

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        when (request) {
            is OpenRequest.File -> ViewerScreen(source = request.source, onClose = navigator::closeOverlay, modifier = modifier)
            is OpenRequest.Image -> ImageViewerPane(uri = request.uri, modifier = modifier)
            is OpenRequest.Video, null -> {
                val path = (request as? OpenRequest.Video)?.path
                val startEditing = videoEditor.rememberStartEditing()
                PlayerPane(
                    path = path,
                    isFullscreen = navigator.isFullscreen,
                    onToggleFullscreen = { navigator.setFullscreen(!navigator.isFullscreen) },
                    onStartEdit = { durationUs -> path?.let { startEditing(it, durationUs) } },
                    modifier = modifier,
                )
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface MainlayerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: MainLayerViewer): ViewerProvider
}
