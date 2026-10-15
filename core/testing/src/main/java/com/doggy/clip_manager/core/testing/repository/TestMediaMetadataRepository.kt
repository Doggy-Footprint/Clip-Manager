package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class TestMediaMetadataRepository : MediaMetadataRepository {
    private val favorites = MutableStateFlow<List<Favorite>>(emptyList())
    private val bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    private var nextId = 1L

    override fun observeFavorite(fp: String): Flow<Boolean> = favorites.map { list -> list.any { it.fingerprint == fp } }

    override suspend fun toggleFavorite(fp: String, kind: MediaKind) {
        favorites.update { list ->
            if (list.any { it.fingerprint == fp }) list.filterNot { it.fingerprint == fp } else list + Favorite(fp, kind)
        }
    }

    override fun observeBookmarks(fp: String): Flow<List<Bookmark>> =
        bookmarks.map { list -> list.filter { it.fingerprint == fp }.sortedWith(compareBy({ it.position }, { it.id })) }

    override suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long {
        val id = nextId++
        bookmarks.update { it + Bookmark(id, fp, kind, position) }
        return id
    }

    override suspend fun removeBookmark(id: Long) {
        bookmarks.update { list -> list.filterNot { it.id == id } }
    }

    override fun observeAllFavorites(): Flow<List<Favorite>> = favorites

    override fun observeAllBookmarks(): Flow<List<Bookmark>> = bookmarks

    override suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?) {
        if (fromFp == toFp) return
        favorites.value.firstOrNull { it.fingerprint == fromFp }?.let { source ->
            favorites.update { list -> if (list.any { it.fingerprint == toFp }) list else list + Favorite(toFp, source.kind) }
        }
        val existing = bookmarks.value.filter { it.fingerprint == toFp }.mapTo(mutableSetOf()) { it.position }
        bookmarks.value.filter { it.fingerprint == fromFp }.sortedBy { it.position }.forEach { source ->
            val position = mapPosition(source.position) ?: return@forEach
            if (existing.add(position)) addBookmark(toFp, source.kind, position)
        }
    }
}
