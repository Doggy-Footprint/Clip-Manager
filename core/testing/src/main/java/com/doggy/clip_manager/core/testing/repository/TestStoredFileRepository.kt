package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileOrder
import com.doggy.clip_manager.core.model.StoredFileQuery

class TestStoredFileRepository(var files: List<StoredFile> = emptyList(), var failure: Throwable? = null) : StoredFileRepository {
    override suspend fun find(query: StoredFileQuery): Result<List<StoredFile>> {
        failure?.let { return Result.failure(it) }
        val found = files.filter { query.accepts(it) }.sortedByDescending {
            when (query.order) {
                StoredFileOrder.NEWEST -> it.modifiedMillis
                StoredFileOrder.LARGEST -> it.sizeBytes
            }
        }
        return Result.success(found.take(query.limit ?: found.size))
    }

    private fun StoredFileQuery.accepts(stored: StoredFile): Boolean =
        stored.sizeBytes >= minBytes &&
            (extensions.isEmpty() || extensions.any { stored.file.name.endsWith(".$it", ignoreCase = true) }) &&
            (under?.let { stored.file != it && stored.file.startsWith(it) } ?: true)
}
