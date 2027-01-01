package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

@Singleton
class SourceReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val archives: ArchiveRepository,
) {
    private val copies: File get() = File(context.cacheDir, "viewer_cache")
    private val cacheDir: File by lazy { copies.apply { deleteRecursively() } }

    suspend fun localFile(source: FileOperationSource): File = when (source) {
        is FileOperationSource.Local -> source.file
        is FileOperationSource.Content -> cached("${source.uri}\n${contentVersionOf(Uri.parse(source.uri)).orEmpty()}", source.name) { target ->
            val job = currentCoroutineContext().job
            context.contentResolver.openInputStream(Uri.parse(source.uri))?.use { input -> target.outputStream().use { input.stoppedBy(job).copyTo(it) } }
                ?: throw UserFacingException("파일을 열 수 없습니다")
        }
        is FileOperationSource.Archived -> {
            val archive = source.archive
            cached("${archive.absolutePath}\n${archive.length()}\n${archive.lastModified()}\n${source.path}", source.name) {
                archives.unpack(archive, source.path, source.password, it, TransferMeter())
            }
        }
    }

    suspend fun openSeekable(source: FileOperationSource): ParcelFileDescriptor? = withContext(Dispatchers.IO) {
        when (source) {
            is FileOperationSource.Local -> ParcelFileDescriptor.open(source.file, ParcelFileDescriptor.MODE_READ_ONLY)
            is FileOperationSource.Content -> wholeFileBehind(Uri.parse(source.uri))
            is FileOperationSource.Archived -> null
        }
    }

    fun isCopy(file: File): Boolean = file.startsWith(copies)

    suspend fun uri(source: FileOperationSource): String = when (source) {
        is FileOperationSource.Content -> source.uri
        is FileOperationSource.Local, is FileOperationSource.Archived -> Uri.fromFile(localFile(source)).toString()
    }

    suspend fun readText(source: FileOperationSource): String = when (source) {
        is FileOperationSource.Local -> source.file.readText(Charsets.UTF_8)
        is FileOperationSource.Content -> context.contentResolver.openInputStream(Uri.parse(source.uri))
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw UserFacingException("파일을 열 수 없습니다")
        is FileOperationSource.Archived -> archives.open(source.archive, source.path, source.password).toString(Charsets.UTF_8)
    }

    private fun wholeFileBehind(uri: Uri): ParcelFileDescriptor? {
        val descriptor = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (e: FileNotFoundException) {
            null
        } catch (e: RuntimeException) {
            null
        }
        if (descriptor == null || descriptor.statSize >= 0) return descriptor
        descriptor.close()
        return null
    }

    private fun contentVersionOf(uri: Uri): String? = try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            CONTENT_VERSION_COLUMNS.joinToString("\n") { column ->
                cursor.getColumnIndex(column).takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getString).orEmpty()
            }
        }
    } catch (e: RuntimeException) {
        null
    }

    private suspend fun cached(key: String, name: String, write: suspend (File) -> Unit): File {
        val folder = File(cacheDir, digestOf(key)).apply { mkdirs() }
        val target = File(folder, onDiskName(name))
        if (target.exists()) return target
        withPartial(folder) { partial ->
            write(partial)
            partial.renameTo(target)
        }
        return target
    }

    private fun digestOf(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(DIGEST_BYTES).joinToString("") { "%02x".format(it) }

    private companion object {
        const val DIGEST_BYTES = 16
        val CONTENT_VERSION_COLUMNS = listOf(
            OpenableColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
    }
}
