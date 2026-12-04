package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.FileListing
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.last
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

private val TYPING_PAUSE = 250.milliseconds
private const val INITIAL_SLOTS = 16

data class FolderSearch(val query: String, val results: List<FileEntry> = emptyList(), val complete: Boolean = false)

internal fun searchFolder(
    root: File,
    query: String,
    options: ListingOptions,
    list: suspend (File) -> List<FileEntry>,
): Flow<FolderSearch> = flow {
    if (query.isNotBlank()) delay(TYPING_PAUSE)
    val results = Matches()
    emit(FolderSearch(query))
    val pending = ArrayDeque<File>()
    if (query.isNotBlank()) pending.add(root)
    while (pending.isNotEmpty()) {
        val children = FileListing.arrange(list(pending.removeFirst()), options)
        val matches = children.filter { it.file.name.contains(query, ignoreCase = true) }
        if (matches.isNotEmpty()) {
            results.addAll(matches)
            emit(FolderSearch(query, results.snapshot()))
        }
        children.filter { it.isDirectory }.forEach { pending.addLast(it.file) }
    }
    emit(FolderSearch(query, results.snapshot(), complete = true))
}.flowOn(Dispatchers.IO)

internal fun refreshSearch(
    shown: FolderSearch,
    root: File,
    options: ListingOptions,
    list: suspend (File) -> List<FileEntry>,
): Flow<FolderSearch> = flow {
    emit(shown.copy(results = shown.results.filter { it.file.exists() }))
    emit(searchFolder(root, shown.query, options, list).last())
}.flowOn(Dispatchers.IO)

private class Matches {
    private var slots = arrayOfNulls<FileEntry>(INITIAL_SLOTS)
    private var count = 0

    fun addAll(entries: List<FileEntry>) {
        if (count + entries.size > slots.size) slots = slots.copyOf(maxOf(slots.size * 2, count + entries.size))
        entries.forEach { slots[count++] = it }
    }

    fun snapshot(): List<FileEntry> = MatchesSnapshot(slots, count)
}

private class MatchesSnapshot(private val slots: Array<FileEntry?>, override val size: Int) : AbstractList<FileEntry>() {
    override fun get(index: Int): FileEntry {
        if (index !in 0 until size) throw IndexOutOfBoundsException("index $index, size $size")
        return checkNotNull(slots[index])
    }
}

internal fun locationOf(file: File, root: File, rootLabel: String): String {
    val relative = file.parentFile?.relativeToOrNull(root)?.invariantSeparatorsPath ?: return file.parent.orEmpty()
    return if (relative.isEmpty()) rootLabel else "$rootLabel/$relative"
}
