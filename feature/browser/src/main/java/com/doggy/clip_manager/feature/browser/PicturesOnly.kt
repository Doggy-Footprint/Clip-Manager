package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.operation.ArchiveEntry
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

private const val MAC_METADATA_FOLDER = "__MACOSX"

private val ArchiveEntry.isHidden: Boolean
    get() = path.substringAfterLast('/').let { it.startsWith(".") || it == MAC_METADATA_FOLDER }

internal suspend fun ArchiveRepository.holdsOnlyPictures(archive: File, password: CharArray?): Boolean =
    (pictureCount(archive, password, "") ?: 0) > 0

private suspend fun ArchiveRepository.pictureCount(archive: File, password: CharArray?, path: String): Int? {
    val (folders, files) = list(archive, path, password).entries.filterNot { it.isHidden }.partition { it.isDirectory }
    if (files.any { ViewerKind.of(it.path) != ViewerKind.IMAGE }) return null
    return files.size + folders.sumOf { pictureCount(archive, password, it.path) ?: return null }
}
