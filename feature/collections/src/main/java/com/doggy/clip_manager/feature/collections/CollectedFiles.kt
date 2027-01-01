package com.doggy.clip_manager.feature.collections

import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.model.holding
import java.io.File

private const val LIMIT_GROWTH = 4
private const val NO_MEDIA_MARK = ".nomedia"

internal class CollectedFiles(
    private val stored: StoredFileRepository,
    private val archives: ArchiveRepository,
    private val root: File,
    private val volumes: List<StorageVolume>,
) {
    private val mediaHidden = HashMap<File, Boolean>()

    suspend fun find(collection: FileCollection): Result<List<CollectedFile>> {
        val asked = collection.query(root)
        var query = asked
        while (true) {
            val found = stored.find(query).getOrElse { return Result.failure(it) }
            val shown = found.mapNotNull(::shownFile).distinctBy { it.file.path }
            val wanted = asked.limit ?: return Result.success(shown)
            val limit = query.limit ?: wanted
            if (shown.size >= wanted || found.size < limit) return Result.success(shown.take(wanted))
            query = query.copy(limit = limit * LIMIT_GROWTH)
        }
    }

    private fun shownFile(stored: StoredFile): CollectedFile? {
        val file = stored.file
        val volume = volumes.holding(file)
        val top = volume?.root ?: root
        val path = file.path.removePrefix(top.path).trim('/')
        if (path.startsWith('.') || "/." in path) return null
        if (ViewerKind.of(file.name).mediaKind != null && hidesMedia(file.parentFile, top)) return null
        val location = listOfNotNull(volume?.label, path.substringBeforeLast('/', "").ifEmpty { null }).joinToString("/")
        return CollectedFile(file, location, stored.sizeBytes, stored.modifiedMillis, archives.isArchive(file))
    }

    private fun hidesMedia(folder: File?, top: File): Boolean {
        if (folder == null || folder == top) return false
        return mediaHidden.getOrPut(folder) { File(folder, NO_MEDIA_MARK).exists() || hidesMedia(folder.parentFile, top) }
    }
}
