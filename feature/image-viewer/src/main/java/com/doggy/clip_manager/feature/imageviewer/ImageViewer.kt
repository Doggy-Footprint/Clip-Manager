package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.util.Optional
import javax.inject.Inject

internal class ImageViewer @Inject constructor(
    private val sources: SourceReader,
    private val editor: Optional<FileInfoEditor>,
) : ViewerProvider {
    override val kinds = setOf(ViewerKind.IMAGE)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        if (request !is OpenRequest.Overlay) return
        val operations: OperationViewModel = hiltViewModel()
        ImageViewerScreen(hiltViewModel(), sources, editor.orElse(null), request, operations::filesChanged, modifier)
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ImageViewerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: ImageViewer): ViewerProvider

    @Binds
    fun photoIndex(index: SystemPhotoIndex): PhotoIndex
}
