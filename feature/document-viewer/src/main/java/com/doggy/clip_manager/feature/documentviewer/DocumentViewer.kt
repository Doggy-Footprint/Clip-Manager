package com.doggy.clip_manager.feature.documentviewer

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.rememberViewerState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class DocumentViewer @Inject constructor(private val sources: SourceReader) : ViewerProvider {
    override val kinds = setOf(ViewerKind.PDF, ViewerKind.TEXT, ViewerKind.UNSUPPORTED)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        if (request is OpenRequest.File) {
            DocumentViewerScreen(source = request.source, onClose = navigator::closeOverlay, sources = sources, modifier = modifier)
        }
    }
}

private sealed interface Document {
    data class Pdf(val path: String) : Document

    data class Text(val content: String) : Document
}

@Composable
internal fun DocumentViewerScreen(
    source: FileOperationSource,
    onClose: () -> Unit,
    sources: SourceReader,
    modifier: Modifier = Modifier,
) {
    val state = rememberViewerState(source) {
        when (ViewerKind.of(source.name)) {
            ViewerKind.PDF -> Document.Pdf(sources.localFile(source).absolutePath)
            ViewerKind.TEXT -> Document.Text(sources.readText(source))
            else -> error("지원하지 않는 형식입니다")
        }
    }
    ViewerFrame(state, onClose = onClose, modifier = modifier, title = source.name) { document ->
        when (document) {
            is Document.Pdf -> PdfViewerContent(path = document.path)
            is Document.Text -> Text(
                text = document.content,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun PdfViewerContent(path: String) {
    var pageIndex by remember(path) { mutableIntStateOf(0) }
    var pageCount by remember(path) { mutableIntStateOf(0) }
    var bitmap by remember(path, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(path, pageIndex) {
        val (bmp, count) = withContext(Dispatchers.IO) {
            ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val count = renderer.pageCount
                    val safeIndex = pageIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
                    val rendered = if (count > 0) {
                        renderer.openPage(safeIndex).use { page ->
                            Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888).also {
                                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    } else null
                    rendered to count
                }
            }
        }
        bitmap = bmp
        pageCount = count
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) {
                Icon(ClipIcons.SkipPrevious, contentDescription = null)
            }
            Text("${pageIndex + 1}/$pageCount", modifier = Modifier.align(Alignment.CenterVertically))
            IconButton(onClick = { if (pageIndex < pageCount - 1) pageIndex++ }, enabled = pageIndex < pageCount - 1) {
                Icon(ClipIcons.SkipNext, contentDescription = null)
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface DocumentViewerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: DocumentViewer): ViewerProvider
}
