package com.doggy.clip_manager.core.data

import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

object FileListing {
    fun isVideo(name: String): Boolean = ViewerKind.of(name) == ViewerKind.VIDEO

    fun list(dir: File): List<FileEntry> {
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { !it.name.startsWith(".") }
            .map { FileEntry(it, it.isDirectory, if (it.isDirectory) false else isVideo(it.name)) }
            .sortedWith(
                compareByDescending<FileEntry> { it.isDirectory }
                    .thenBy { it.file.name.lowercase() }
            )
    }
}
