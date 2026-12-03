package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

data class FolderSearch(val query: String, val results: List<FileEntry> = emptyList(), val complete: Boolean = false)

internal fun searchFolder(
    root: File,
    query: String,
    options: ListingOptions,
    list: suspend (File) -> List<FileEntry>,
): Flow<FolderSearch> = flow {
    var results = emptyList<FileEntry>()
    emit(FolderSearch(query))
    val pending = ArrayDeque<File>()
    if (query.isNotBlank()) pending.add(root)
    while (pending.isNotEmpty()) {
        val children = FileListing.arrange(list(pending.removeFirst()), options)
        val matches = children.filter { it.file.name.contains(query, ignoreCase = true) }
        if (matches.isNotEmpty()) {
            results = results + matches
            emit(FolderSearch(query, results))
        }
        children.filter { it.isDirectory }.forEach { pending.addLast(it.file) }
    }
    emit(FolderSearch(query, results, complete = true))
}.flowOn(Dispatchers.IO)

internal fun locationOf(file: File, root: File, rootLabel: String): String {
    val relative = file.parentFile?.relativeToOrNull(root)?.invariantSeparatorsPath ?: return file.parent.orEmpty()
    return if (relative.isEmpty()) rootLabel else "$rootLabel/$relative"
}
