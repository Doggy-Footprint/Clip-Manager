package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class ShownImage(val name: String, val uri: String)

internal class ShownImages(private val resolver: ContentResolver, private val sources: SourceReader) {
    private val mutex = Mutex()
    private val resolved = HashMap<OpenRequest.Overlay, ShownImage>()

    suspend fun of(request: OpenRequest.Overlay): ShownImage = mutex.withLock {
        resolved.getOrPut(request) { withContext(Dispatchers.IO) { resolve(request) } }
    }

    private suspend fun resolve(request: OpenRequest.Overlay): ShownImage {
        val uri = when (request) {
            is OpenRequest.Image -> request.uri
            is OpenRequest.File -> sources.uri(request.source)
        }
        return ShownImage(resolver.fileNameOf(request), uri)
    }
}

internal fun ContentResolver.fileNameOf(request: OpenRequest.Overlay): String = when (request) {
    is OpenRequest.Image -> Uri.parse(request.uri).let { text(it, OpenableColumns.DISPLAY_NAME) ?: it.lastPathSegment.orEmpty() }
    is OpenRequest.File -> request.source.name
}

internal fun ContentResolver.storedPathOf(request: OpenRequest.Overlay): String? = when (request) {
    is OpenRequest.Image -> storedPathOf(request.uri)
    is OpenRequest.File -> when (val source = request.source) {
        is FileOperationSource.Local -> source.file.path
        is FileOperationSource.Content -> storedPathOf(source.uri)
        is FileOperationSource.Archived -> null
    }
}

internal fun ContentResolver.requestShowing(path: String, before: OpenRequest.Overlay): OpenRequest.Overlay = when {
    before !is OpenRequest.Image || storedPathOf(before.uri) == path -> before
    else -> uriBeside(before.uri, path)?.let { OpenRequest.Image(it) } ?: OpenRequest.File(FileOperationSource.Local(File(path)))
}

private fun ContentResolver.uriBeside(uri: String, path: String): String? {
    val collection = Uri.parse(uri.substringBeforeLast('/'))
    val id = text(collection, MediaStore.MediaColumns._ID, "${MediaStore.MediaColumns.DATA} = ?", path) ?: return null
    return Uri.withAppendedPath(collection, id).toString()
}

private fun ContentResolver.storedPathOf(uri: String): String? = text(Uri.parse(uri), MediaStore.MediaColumns.DATA)

private fun ContentResolver.text(uri: Uri, column: String, where: String? = null, vararg values: String): String? = try {
    query(uri, arrayOf(column), where, values.takeIf { where != null }, null)?.use { cursor ->
        val index = cursor.getColumnIndex(column)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
