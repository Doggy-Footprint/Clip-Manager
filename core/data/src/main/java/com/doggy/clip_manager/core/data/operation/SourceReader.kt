package com.doggy.clip_manager.core.data.operation

import android.content.Context
import android.net.Uri
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

class SourceReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val archives: ArchiveRepository,
) {
    private val cacheDir: File by lazy { File(context.cacheDir, "viewer_cache").apply { mkdirs() } }

    suspend fun localFile(source: FileOperationSource): File = when (source) {
        is FileOperationSource.Local -> source.file
        is FileOperationSource.Content -> cacheFile(source.name).also { target ->
            context.contentResolver.openInputStream(Uri.parse(source.uri))?.use { input -> target.outputStream().use { input.copyTo(it) } }
                ?: throw IllegalStateException("URI를 열 수 없습니다")
        }
        is FileOperationSource.Archived -> cacheFile(source.name).also {
            archives.unpack(source.archive, source.path, source.password, it, TransferMeter())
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
            ?: throw IllegalStateException("URI를 열 수 없습니다")
        is FileOperationSource.Archived -> archives.open(source.archive, source.path, source.password).toString(Charsets.UTF_8)
    }

    private fun cacheFile(name: String): File = File(cacheDir, "${UUID.randomUUID()}_$name")
}
