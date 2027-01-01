package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.graphics.Bitmap
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val JPEG_QUALITY = 90

internal enum class CoverChange { NONE, RUNNING, FAILED }

@Singleton
internal class TrackCovers @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sources: SourceReader,
    private val archives: ArchiveRepository,
    private val fileInfo: FileInfoRepository,
) {
    private val root by lazy { File(context.noBackupFilesDir, "audio_covers") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _change = MutableStateFlow(CoverChange.NONE)

    val change: StateFlow<CoverChange> = _change.asStateFlow()

    suspend fun imagesOf(coverPath: String?): List<File> = if (coverPath == null) {
        emptyList()
    } else {
        withContext(Dispatchers.IO) {
            val cover = File(coverPath)
            if (cover.isFile) setHolding(cover)?.listFiles()?.sortedBy { it.name } ?: listOf(cover) else emptyList()
        }
    }

    suspend fun bitmap(picture: FileOperationSource, maxPx: Int = IMAGE_MAX_PX): Bitmap? = withContext(Dispatchers.IO) {
        try {
            decodeImage(bytesOf(picture), maxPx)
        } catch (_: IOException) {
            null
        } catch (_: ArchiveException) {
            null
        }
    }

    fun choose(fingerprint: String, picked: FileOperationSource) = launchChange {
        val cover = withContext(Dispatchers.IO) { store(picked) }
        if (cover != null) replace(fingerprint, cover.path)
        cover != null
    }

    fun clear(fingerprint: String) = launchChange {
        replace(fingerprint, null)
        true
    }

    fun failureShown() {
        _change.compareAndSet(CoverChange.FAILED, CoverChange.NONE)
    }

    private fun launchChange(act: suspend () -> Boolean) {
        if (_change.value == CoverChange.RUNNING) return
        _change.value = CoverChange.RUNNING
        scope.launch { _change.value = if (act()) CoverChange.NONE else CoverChange.FAILED }
    }

    private suspend fun replace(fingerprint: String, coverPath: String?) {
        val previous = fileInfo.observe(fingerprint).first().coverPath
        fileInfo.setCover(fingerprint, coverPath)
        if (previous == null) return
        val kept = fileInfo.observeByPath().first().values.mapNotNull { it.coverPath }.distinct()
        withContext(Dispatchers.IO) {
            val set = setHolding(File(previous))
            if (set != null && kept.none { setHolding(File(it))?.canonicalFile == set.canonicalFile }) set.deleteRecursively()
        }
    }

    private suspend fun store(picked: FileOperationSource): File? {
        val set = File(root, UUID.randomUUID().toString())
        var cover: File? = null
        try {
            set.mkdirs()
            cover = imagesIn(picked, set)
        } catch (_: IOException) {
            cover = null
        } catch (_: SecurityException) {
            cover = null
        } catch (_: ArchiveException) {
            cover = null
        } finally {
            if (cover == null) set.deleteRecursively()
        }
        return cover
    }

    private suspend fun imagesIn(picked: FileOperationSource, set: File): File? {
        val file = sources.localFile(picked)
        if (!archives.isArchive(file)) return decodeImage(file.readBytes())?.saveIn(set, 0)
        return imagePaths(file, "").sortedWith(NaturalOrder)
            .mapIndexedNotNull { index, path -> decodeImage(archives.open(file, path))?.saveIn(set, index) }
            .firstOrNull()
    }

    private suspend fun bytesOf(picture: FileOperationSource): ByteArray = when (picture) {
        is FileOperationSource.Archived -> archives.open(picture.archive, picture.path, picture.password)
        is FileOperationSource.Local, is FileOperationSource.Content -> sources.localFile(picture).readBytes()
    }

    private suspend fun imagePaths(archive: File, folder: String): List<String> =
        archives.list(archive, folder).entries.flatMap { entry ->
            when {
                entry.isDirectory -> imagePaths(archive, entry.path)
                ViewerKind.of(entry.path) == ViewerKind.IMAGE -> listOf(entry.path)
                else -> emptyList()
            }
        }

    private fun Bitmap.saveIn(set: File, index: Int): File {
        val (format, extension) = if (hasAlpha()) Bitmap.CompressFormat.PNG to "png" else Bitmap.CompressFormat.JPEG to "jpg"
        return File(set, "%05d.%s".format(index, extension)).also { file ->
            file.outputStream().use { compress(format, JPEG_QUALITY, it) }
        }
    }

    private fun setHolding(cover: File): File? = try {
        cover.parentFile?.takeIf { it.canonicalFile.parentFile == root.canonicalFile }
    } catch (_: IOException) {
        null
    }
}
