package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery

interface StoredFileRepository {
    suspend fun find(query: StoredFileQuery): Result<List<StoredFile>>
}
