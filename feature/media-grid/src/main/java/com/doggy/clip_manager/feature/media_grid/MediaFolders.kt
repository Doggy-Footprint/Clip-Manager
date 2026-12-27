package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.model.MediaEntry
import java.io.File

internal data class MediaFolder(val path: String, val depth: Int, val files: Int) {
    val name: String get() = path.substringAfterLast('/')
}

internal fun foldersHolding(entries: List<MediaEntry>, volumes: List<File>, chosen: Set<String>): List<MediaFolder> {
    val filesByFolder = HashMap<String, Int>()
    entries.mapNotNull { it.filePath }.forEach { path ->
        foldersAbove(File(path), volumes).forEach { folder -> filesByFolder[folder] = (filesByFolder[folder] ?: 0) + 1 }
    }
    val paths = (filesByFolder.keys + chosen).sortedWith(compareBy(NaturalOrder) { it.replace('/', FIRST_IN_ORDER) })
    return paths.map { path -> MediaFolder(path, depth = paths.count { path.isBelow(it) }, files = filesByFolder[path] ?: 0) }
}

private fun foldersAbove(file: File, volumes: List<File>): List<String> {
    val volume = volumes.firstOrNull { file.startsWith(it) }
    val parents = generateSequence(file.parentFile) { it.parentFile }
    return if (volume == null) parents.take(1).map { it.path }.toList() else parents.takeWhile { it.startsWith(volume) }.map { it.path }.toList()
}

private const val FIRST_IN_ORDER = '\u0001'
