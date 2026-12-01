package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.Flow

interface MediaMetadataRepository {
    fun observeFavorite(fp: String): Flow<Boolean>

    suspend fun toggleFavorite(fp: String, kind: MediaKind)

    fun observeBookmarks(fp: String): Flow<List<Bookmark>>

    suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long

    suspend fun removeBookmark(id: Long)

    fun observeAllFavorites(): Flow<List<Favorite>>

    fun observeAllBookmarks(): Flow<List<Bookmark>>

    suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?)
}
