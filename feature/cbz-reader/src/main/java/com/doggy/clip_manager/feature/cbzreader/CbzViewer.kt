package com.doggy.clip_manager.feature.cbzreader

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.ui.ViewerFrame
import com.doggy.clip_manager.core.ui.ViewerState
import com.doggy.clip_manager.core.ui.loadViewerState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CbzViewer @Inject constructor(private val books: CbzBooks) : ViewerProvider {
    override val kinds = setOf(ViewerKind.CBZ)

    @Composable
    override fun Content(request: OpenRequest?, modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        if (request is OpenRequest.File) {
            CbzViewerScreen(source = request.source, onClose = navigator::closeOverlay, books = books, modifier = modifier)
        }
    }
}

internal sealed interface CbzContent {
    data class Pages(val archive: File, val entries: List<String>, val password: CharArray?, val startPage: Int) : CbzContent

    data class PasswordRequired(val archive: File, val wrong: Boolean) : CbzContent
}

internal class CbzBooks @Inject constructor(
    private val sources: SourceReader,
    private val archives: ArchiveRepository,
    private val store: CbzReadingStore,
) {
    suspend fun open(source: FileOperationSource, overridePassword: CharArray?): CbzContent {
        val archiveFile = sources.localFile(source)
        val password = overridePassword ?: (source as? FileOperationSource.Archived)?.password
        val listing = archives.list(archiveFile, "", password)
        when (val reason = listing.failureReason) {
            ArchiveFailure.PASSWORD_REQUIRED -> return CbzContent.PasswordRequired(archiveFile, wrong = false)
            ArchiveFailure.WRONG_PASSWORD -> return CbzContent.PasswordRequired(archiveFile, wrong = true)
            null -> Unit
            else -> error(reason.message)
        }
        val images = listing.entries
            .filter { !it.isDirectory && ViewerKind.of(it.path) == ViewerKind.IMAGE }
            .sortedBy { it.path.lowercase() }
            .map { it.path }
        val startPage = store.lastPage(source.bookKey)?.coerceIn(0, max(images.size - 1, 0)) ?: 0
        return CbzContent.Pages(archiveFile, images, password, startPage)
    }

    fun savePage(source: FileOperationSource, page: Int) = store.savePage(source.bookKey, page)

    var direction: CbzDirection
        get() = store.direction
        set(value) {
            store.direction = value
        }

    suspend fun page(pages: CbzContent.Pages, index: Int): ByteArray =
        archives.open(pages.archive, pages.entries[index.coerceIn(0, pages.entries.size - 1)], pages.password)
}

@Composable
internal fun CbzViewerScreen(
    source: FileOperationSource,
    onClose: () -> Unit,
    books: CbzBooks,
    modifier: Modifier = Modifier,
) {
    var state by remember(source) { mutableStateOf<ViewerState<CbzContent>>(ViewerState.Loading) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(source) { state = loadViewerState { books.open(source, null) } }

    val current = state
    val pages = (current as? ViewerState.Ready)?.value as? CbzContent.Pages
    val immersive = pages != null && pages.entries.isNotEmpty()
    ViewerFrame(current, onClose = onClose, modifier = modifier, title = source.name, immersive = immersive) { content ->
        when (content) {
            is CbzContent.Pages -> CbzPages(content, books, onClose) { books.savePage(source, it) }
            is CbzContent.PasswordRequired -> {
                var input by remember(content.archive) { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = onClose,
                    title = { Text("암호") },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                            )
                            if (content.wrong) Text("암호가 올바르지 않습니다")
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { scope.launch { state = loadViewerState { books.open(source, input.toCharArray()) } } }) {
                            Text("확인")
                        }
                    },
                    dismissButton = { TextButton(onClick = onClose) { Text("취소") } },
                )
            }
        }
    }
}

@Composable
private fun CbzPages(pages: CbzContent.Pages, books: CbzBooks, onClose: () -> Unit, onPageChange: (Int) -> Unit) {
    if (pages.entries.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("이미지가 없습니다") }
        return
    }
    CbzReader(
        title = pages.archive.name.substringBeforeLast('.', pages.archive.name),
        pageCount = pages.entries.size,
        initialPage = pages.startPage,
        initialDirection = books.direction,
        loadPage = { index, maxSidePx ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = books.page(pages, index)
                    if (maxSidePx == null) {
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        var sample = 1
                        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSidePx) sample *= 2
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    }
                }.getOrNull()
            }
        },
        onClose = onClose,
        onPageChange = onPageChange,
        onDirectionChange = { books.direction = it },
    )
}

@Module
@InstallIn(SingletonComponent::class)
internal interface CbzReaderModule {
    @Binds
    @IntoSet
    fun viewer(viewer: CbzViewer): ViewerProvider
}
