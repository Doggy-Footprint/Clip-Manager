package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.VideoEditor
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.LocalViewerFileActions
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.rememberViewerState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class VideoViewer @Inject constructor(
    private val videoEditor: VideoEditor,
    private val sources: SourceReader,
) : ViewerProvider {
    override val kinds = setOf(ViewerKind.VIDEO)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        when (request) {
            is OpenRequest.File -> {
                val state = rememberViewerState(request.source) {
                    sources.localFile(request.source).let { LocalVideo(it.absolutePath, it.length()) }
                }
                ViewerFrame(state, onClose = navigator::closeOverlay, modifier = modifier) { video ->
                    PlayerPane(
                        path = video.path,
                        isFullscreen = false,
                        onToggleFullscreen = {},
                        sizeBytes = video.sizeBytes,
                        queue = PlayQueue(navigator, request),
                    )
                }
            }
            is OpenRequest.Video, null -> {
                val path = (request as? OpenRequest.Video)?.path
                val startEditing = videoEditor.rememberStartEditing()
                PlayerPane(
                    path = path,
                    isFullscreen = navigator.isFullscreen,
                    onToggleFullscreen = { navigator.setFullscreen(!navigator.isFullscreen) },
                    onClose = navigator::closeVideo,
                    onStartEdit = { durationUs -> path?.let { startEditing(it, durationUs) } },
                    queue = request?.let { PlayQueue(navigator, it) },
                    fileActions = LocalViewerFileActions.current,
                    allowPictureInPicture = true,
                    modifier = modifier,
                )
            }
            is OpenRequest.Image -> Unit
        }
    }
}

private data class LocalVideo(val path: String, val sizeBytes: Long)

@Module
@InstallIn(SingletonComponent::class)
internal interface VideoPlayerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: VideoViewer): ViewerProvider
}
