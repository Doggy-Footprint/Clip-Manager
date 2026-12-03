package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.ViewerState
import com.doggy.clip_manager.core.ui.loadViewerState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class ImageViewer @Inject constructor(private val sources: SourceReader) : ViewerProvider {
    override val kinds = setOf(ViewerKind.IMAGE)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        if (request !is OpenRequest.Overlay) return
        val navigator = LocalExtensionNavigator.current
        val resolver = LocalContext.current.contentResolver
        val shown = remember(resolver) { ShownImages(resolver, sources) }
        val queue = remember(request, navigator.openState) { navigator.queueAround(request) }
        val title by produceState("", request) {
            value = (loadViewerState { shown.of(request) } as? ViewerState.Ready)?.value?.name.orEmpty()
        }
        var infoShown by remember { mutableStateOf(false) }
        var turns by remember(request) { mutableIntStateOf(0) }
        ViewerFrame(
            ViewerState.Ready(queue),
            onClose = navigator::closeOverlay,
            modifier = modifier,
            title = title,
            actions = {
                IconButton(onClick = { turns++ }) {
                    Icon(Icons.Outlined.Rotate90DegreesCw, contentDescription = stringResource(R.string.feature_image_viewer_rotate))
                }
                IconButton(onClick = { infoShown = true }) {
                    Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.feature_image_viewer_info))
                }
            },
        ) { pages ->
            ImagePager(pages, onSettled = { page -> navigator.openAdjacent(request, page - pages.index) }) { page, isCurrent ->
                ImagePage(shown, page, isCurrent, turns = if (page == request) turns else 0)
            }
        }
        if (infoShown) ImageInfoDialog(shown, request, onDismiss = { infoShown = false })
    }
}

internal data class ShownImage(val name: String, val uri: String)

internal class ShownImages(private val resolver: ContentResolver, private val sources: SourceReader) {
    private val mutex = Mutex()
    private val resolved = HashMap<OpenRequest.Overlay, ShownImage>()

    suspend fun of(request: OpenRequest.Overlay): ShownImage = mutex.withLock {
        resolved.getOrPut(request) { withContext(Dispatchers.IO) { resolve(request) } }
    }

    private suspend fun resolve(request: OpenRequest.Overlay): ShownImage = when (request) {
        is OpenRequest.Image -> ShownImage(resolver.displayName(request.uri), request.uri)
        is OpenRequest.File -> ShownImage(request.source.name, sources.uri(request.source))
    }
}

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
