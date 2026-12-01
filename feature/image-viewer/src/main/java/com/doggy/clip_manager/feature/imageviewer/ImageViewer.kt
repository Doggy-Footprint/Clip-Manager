package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.ViewerState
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
        val resolver = LocalContext.current.contentResolver
        val state = when (request) {
            is OpenRequest.Image -> rememberViewerState(request.uri) { ShownImage(resolver.displayName(request.uri), request.uri) }
            is OpenRequest.File -> rememberViewerState(request.source) { ShownImage(request.source.name, sources.uri(request.source)) }
            is OpenRequest.Video, null -> return
        }
        val title = (state as? ViewerState.Ready)?.value?.name.orEmpty()
        ViewerFrame(state, onClose = navigator::closeOverlay, modifier = modifier, title = title) { image ->
            ImageViewerPane(uri = image.uri)
        }
    }
}

private data class ShownImage(val name: String, val uri: String)

private fun ContentResolver.displayName(uri: String): String {
    val parsed = Uri.parse(uri)
    return query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?: parsed.lastPathSegment.orEmpty()
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ImageViewerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: ImageViewer): ViewerProvider
}
