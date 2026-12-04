package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.net.Uri
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SourceReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val archives: ArchiveRepository,
) {
    private val cacheDir: File by lazy { File(context.cacheDir, "viewer_cache").apply { deleteRecursively() } }

    suspend fun localFile(source: FileOperationSource): File = when (source) {
        is FileOperationSource.Local -> source.file
        is FileOperationSource.Content -> cached(source.uri, source.name) { target ->
            context.contentResolver.openInputStream(Uri.parse(source.uri))?.use { input -> target.outputStream().use { input.copyTo(it) } }
                ?: throw UserFacingException("URI를 열 수 없습니다")
        }
        is FileOperationSource.Archived -> {
            val archive = source.archive
            cached("${archive.absolutePath}\n${archive.length()}\n${archive.lastModified()}\n${source.path}", source.name) {
                archives.unpack(archive, source.path, source.password, it, TransferMeter())
            }
        }
    }

    suspend fun uri(source: FileOperationSource): String = when (source) {
        is FileOperationSource.Content -> source.uri
        is FileOperationSource.Local, is FileOperationSource.Archived -> Uri.fromFile(localFile(source)).toString()
    }

    suspend fun readText(source: FileOperationSource): String = when (source) {
        is FileOperationSource.Local -> source.file.readText(Charsets.UTF_8)
        is FileOperationSource.Content -> context.contentResolver.openInputStream(Uri.parse(source.uri))
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw UserFacingException("URI를 열 수 없습니다")
        is FileOperationSource.Archived -> archives.open(source.archive, source.path, source.password).toString(Charsets.UTF_8)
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
    }
}
