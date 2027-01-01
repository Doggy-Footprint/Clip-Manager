package com.doggy.clip_manager.feature.imageviewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.ContentFingerprint
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.repository.TestAppSettingsRepository
import com.doggy.clip_manager.core.testing.repository.TestFileInfoRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaIdentityRepository
import com.doggy.clip_manager.core.testing.repository.TestMediaMetadataRepository
import com.doggy.clip_manager.core.testing.repository.TestMetadataStore
import com.doggy.clip_manager.core.testing.repository.TestTagRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred

internal class ImageViewerFixture(private val knowsFilesByContent: Boolean = false) {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = TestMetadataStore()
    private val identities = TestMediaIdentityRepository(store = store)
    private val held = mutableMapOf<String, CompletableDeferred<Unit>>()
    private val heldIdentities = object : MediaIdentityRepository by identities {
        override suspend fun resolve(path: String): String? {
            held[path]?.await()
            return if (knowsFilesByContent) contents.resolve(path) else identities.resolve(path)
        }
    }
    val navigator = QueueNavigator()
    val fileInfo = TestFileInfoRepository(store)
    val metadata = TestMediaMetadataRepository(store)
    val appSettings = TestAppSettingsRepository()
    val tags = TestTagRepository(store)
    val messages = mutableListOf<String>()
    var saver = RotationSaver(context)
    var onRefresh: (File) -> Unit = {}
    private val contents = ContentIdentities(metadata)
    private val sources = SourceReader(context, ArchiveRepository())
    private val viewModel by lazy { PhotoViewModel(context, heldIdentities, fileInfo, metadata, saver, { onRefresh(it) }, appSettings) }

    fun readable(path: String, fingerprint: String) = identities.setFingerprint(path, fingerprint)

    fun holdReading(path: String): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { held[path] = it }

    @Composable
    fun Viewer(modifier: Modifier = Modifier, editor: FileInfoEditor? = null) {
        CompositionLocalProvider(LocalExtensionNavigator provides navigator) {
            navigator.openState.overlay?.let { ImageViewerScreen(viewModel, sources, editor, it, { message -> messages += message }, modifier) }
        }
    }
}

private class ContentIdentities(private val metadata: MediaMetadataRepository) : MediaIdentityRepository {
    private data class Known(val size: Long, val modified: Long, val fingerprint: String)

    private val known = ConcurrentHashMap<String, Known>()

    override suspend fun resolve(path: String): String? {
        val file = File(path).takeIf { it.isFile } ?: return null
        val before = known[path]
        if (before != null && before.size == file.length() && before.modified == file.lastModified()) return before.fingerprint
        val now = contentFingerprintOf(file)
        known[path] = Known(file.length(), file.lastModified(), now)
        if (before != null) metadata.copyTo(before.fingerprint, now) { it }
        return now
    }

    override suspend fun onMoved(from: String, to: String) = Unit
}

internal fun contentFingerprintOf(file: File): String = ContentFingerprint.of(file.length()) { file.inputStream() }

internal class QueueNavigator : ExtensionNavigator {
    var closed = 0
    val adjacentOffsets = mutableListOf<Int>()

    override var openState by mutableStateOf(OpenState())
    override var isFullscreen = false
        private set

    override fun open(request: OpenRequest, queue: List<OpenRequest>) {
        openState = openState.open(request, queue)
    }

    override fun adjacent(from: OpenRequest, offset: Int): OpenRequest? = openState.adjacent(from, offset)

    override fun openAdjacent(from: OpenRequest, offset: Int) {
        adjacentOffsets += offset
        openState = openState.openAdjacent(from, offset)
    }

    override fun closeOverlay() {
        closed++
    }

    override fun closeVideo() {
        openState = openState.closeVideo()
    }

    override fun setFullscreen(fullscreen: Boolean) {
        isFullscreen = fullscreen
    }

    override fun openSettings(sectionId: String?) = Unit

    override val browsing: FileOperationSource? = null

    override fun browse(archive: FileOperationSource) = Unit

    override fun consumeBrowse() = Unit
}

internal fun pngFile(dir: File, name: String, width: Int, height: Int): OpenRequest.File {
    val file = File(dir, name)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 60, 40)) }
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return OpenRequest.File(FileOperationSource.Local(file))
}
