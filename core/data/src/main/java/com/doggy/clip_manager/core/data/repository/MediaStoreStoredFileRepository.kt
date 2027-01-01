package com.doggy.clip_manager.core.data.repository

import android.content.Context
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal class MediaStoreStoredFileRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : StoredFileRepository {
    override suspend fun find(query: StoredFileQuery): Result<List<StoredFile>> = Result.success(emptyList())
}
