package com.doggy.clip_manager.core.data

import com.doggy.clip_manager.core.model.ChildCount
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

object FileListing {
    fun isVideo(name: String): Boolean = ViewerKind.of(name) == ViewerKind.VIDEO

    fun list(dir: File): List<FileEntry> {
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { !isHidden(it.name) }
            .map(::entryOf)
            .sortedWith(
                compareByDescending<FileEntry> { it.isDirectory }
                    .thenBy { it.file.name.lowercase() }
            )
    }

    private fun isHidden(name: String): Boolean = name.startsWith(".")

    private fun entryOf(file: File): FileEntry {
        val isDirectory = file.isDirectory
        return FileEntry(
            file = file,
            isDirectory = isDirectory,
            isVideo = !isDirectory && isVideo(file.name),
            sizeBytes = if (isDirectory) 0L else file.length(),
            modifiedMillis = file.lastModified().takeIf { it > 0L },
            children = if (isDirectory) childCountOf(file) else null,
        )
    }

    private fun childCountOf(dir: File): ChildCount? {
        val names = dir.list() ?: return null
        val hidden = names.count(::isHidden)
        return ChildCount(visible = names.size - hidden, hidden = hidden)
    }
}
