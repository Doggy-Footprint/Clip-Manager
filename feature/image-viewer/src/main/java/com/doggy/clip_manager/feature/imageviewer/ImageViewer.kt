package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.runtime.Composable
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

internal class ImageViewer @Inject constructor(private val sources: SourceReader) : ViewerProvider {
    override val kinds = setOf(ViewerKind.IMAGE)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        when (request) {
            is OpenRequest.Image -> ImageViewerPane(uri = request.uri, modifier = modifier)
            is OpenRequest.File -> {
                val state = rememberViewerState(request.source) { sources.uri(request.source) }
                ViewerFrame(state, onClose = navigator::closeOverlay, modifier = modifier) { uri -> ImageViewerPane(uri = uri) }
            }
            is OpenRequest.Video, null -> Unit
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ImageViewerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: ImageViewer): ViewerProvider
}
