package com.doggy.clip_manager.core.data

import com.doggy.clip_manager.core.data.operation.TRASH_DIR_NAME
import com.doggy.clip_manager.core.model.ChildCount
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File

object FileListing {
    fun isVideo(name: String): Boolean = ViewerKind.of(name) == ViewerKind.VIDEO

    fun list(dir: File): List<FileEntry> {
        if (!dir.isDirectory) return emptyList()
        val files = dir.listFiles() ?: return emptyList()
        return files.filter { it.name != TRASH_DIR_NAME }.map(::entryOf)
    }

    fun arrange(entries: List<FileEntry>, options: ListingOptions): List<FileEntry> {
        val key = orderOf(options).let { if (options.descending) it.reversed() else it }
        return entries
            .filter { options.showHidden || !isHidden(it.file.name) }
            .sortedWith(foldersFirst.then(key).then(byName).thenBy { it.file.name })
    }

    private val foldersFirst: Comparator<FileEntry> = compareByDescending { it.isDirectory }

    private val byName: Comparator<FileEntry> = compareBy(NaturalOrder) { it.file.name }

    private fun orderOf(options: ListingOptions): Comparator<FileEntry> = when (options.sort) {
        SortKey.NAME -> byName
        SortKey.DATE -> compareBy { it.modifiedMillis ?: 0L }
        SortKey.SIZE -> compareBy { if (it.isDirectory) it.children?.shown(options.showHidden)?.toLong() ?: 0L else it.sizeBytes }
        SortKey.TYPE -> compareBy(String.CASE_INSENSITIVE_ORDER) { if (it.isDirectory) "" else it.file.extension }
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
        val names = dir.list()?.filter { it != TRASH_DIR_NAME } ?: return null
        val hidden = names.count(::isHidden)
        return ChildCount(visible = names.size - hidden, hidden = hidden)
    }
}
