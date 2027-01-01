package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.VideoEditor
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import com.doggy.clip_manager.core.ui.LocalViewerFileActions
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.rememberViewerState
import com.doggy.clip_manager.feature.videoplayer.export.ExportFormat
import com.doggy.clip_manager.feature.videoplayer.export.ExportRequest
import com.doggy.clip_manager.feature.videoplayer.export.rememberStartExport
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import java.util.Optional
import javax.inject.Inject

internal class VideoViewer @Inject constructor(
    private val videoEditor: VideoEditor,
    private val sources: SourceReader,
    private val infoEditor: Optional<FileInfoEditor>,
) : ViewerProvider {
    override val kinds = setOf(ViewerKind.VIDEO)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        val queue = request?.let { remember(navigator.openState, it) { playQueue(navigator, it) } }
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
                        host = PlayerHost(sizeBytes = video.sizeBytes, queue = queue, infoEditor = infoEditor.orElse(null)),
                    )
                }
            }
            is OpenRequest.Video, null -> {
                val operations = hiltViewModel<OperationViewModel>()
                val startExport = rememberStartExport()
                PlayerPane(
                    path = (request as? OpenRequest.Video)?.path,
                    isFullscreen = navigator.isFullscreen,
                    onToggleFullscreen = { navigator.setFullscreen(!navigator.isFullscreen) },
                    onClose = navigator::closeVideo,
                    allowPictureInPicture = true,
                    host = PlayerHost(
                        queue = queue,
                        fileActions = LocalViewerFileActions.current,
                        infoEditor = infoEditor.orElse(null),
                        onStartEdit = videoEditor.rememberStartEditingRange(),
                        onRename = operations::rename,
                        onSaveScene = { (file, positionMs) ->
                            startExport(ExportRequest(ExportFormat.JPG, listOf(File(file.path)), positionMs = positionMs))
                        },
                        onSaveSound = { file, audioStream -> startExport(ExportRequest(ExportFormat.MP3, listOf(file), audioStream)) },
                    ),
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
