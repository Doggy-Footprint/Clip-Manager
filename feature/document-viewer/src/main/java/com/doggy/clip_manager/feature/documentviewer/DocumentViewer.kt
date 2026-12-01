package com.doggy.clip_manager.feature.documentviewer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.rememberViewerState
import com.doggy.clip_manager.feature.documentviewer.pdf.PdfViewer
import com.doggy.clip_manager.feature.documentviewer.pdf.RendererPdfSession
import com.doggy.clip_manager.feature.documentviewer.text.decodeText
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Inject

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
    data class Pdf(val file: File) : Document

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
            ViewerKind.PDF -> Document.Pdf(sources.localFile(source))
            ViewerKind.TEXT -> Document.Text(decodeText(sources.localFile(source).readBytes()))
            else -> error("지원하지 않는 형식입니다")
        }
    }
    ViewerFrame(state, onClose = onClose, modifier = modifier, title = source.name) { document ->
        when (document) {
            is Document.Pdf -> PdfViewer(session = remember(document) { RendererPdfSession(document.file) })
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

@Module
@InstallIn(SingletonComponent::class)
internal interface DocumentViewerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: DocumentViewer): ViewerProvider
}
