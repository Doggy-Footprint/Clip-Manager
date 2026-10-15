package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.Flow

interface MediaMetadataRepository {
    fun observeFavorite(fp: String): Flow<Boolean>

    suspend fun toggleFavorite(fp: String, kind: MediaKind)

    /** Ordered by position ascending. */
    fun observeBookmarks(fp: String): Flow<List<Bookmark>>

    suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long

    suspend fun removeBookmark(id: Long)

    fun observeAllFavorites(): Flow<List<Favorite>>

    fun observeAllBookmarks(): Flow<List<Bookmark>>

    /**
     * Copies the favorite (OR-ed into [toFp]) and bookmarks of [fromFp] to [toFp], keeping the originals.
     * A bookmark whose [mapPosition] result is null is dropped.
     */
    suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?)
}
