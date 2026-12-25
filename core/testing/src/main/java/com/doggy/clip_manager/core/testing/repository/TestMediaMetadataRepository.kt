package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TestMediaMetadataRepository(private val store: TestMetadataStore = TestMetadataStore()) : MediaMetadataRepository {
    override fun observeFavorite(fp: String): Flow<Boolean> = store.state.map { fp in it.favorites }

    override suspend fun toggleFavorite(fp: String, kind: MediaKind) = store.change {
        copy(favorites = if (fp in favorites) favorites - fp else favorites + (fp to kind))
    }

    override fun observeBookmarks(fp: String): Flow<List<Bookmark>> = store.state.map { it.bookmarksOf(fp) }

    override suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long {
        val id = store.newId()
        store.change { copy(bookmarks = bookmarks + Bookmark(id, fp, kind, position)) }
        return id
    }

    override suspend fun removeBookmark(id: Long) = store.change { copy(bookmarks = bookmarks.filterNot { it.id == id }) }

    override fun observeAllFavorites(): Flow<List<Favorite>> =
        store.state.map { state -> state.favorites.map { (fingerprint, kind) -> Favorite(fingerprint, kind) } }

    override fun observeAllBookmarks(): Flow<List<Bookmark>> = store.state.map { it.bookmarks }

    override suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?) {
        if (fromFp == toFp) return
        store.change {
            val taken = bookmarksOf(toFp).mapTo(mutableSetOf()) { it.position }
            val copied = bookmarksOf(fromFp).mapNotNull { source ->
                mapPosition(source.position)?.takeIf(taken::add)
                    ?.let { source.copy(id = store.newId(), fingerprint = toFp, position = it) }
            }
            copy(
                favorites = favorites[fromFp]?.let { mapOf(toFp to it) + favorites } ?: favorites,
                bookmarks = bookmarks + copied,
                tagLinks = tagLinks + tagLinks.filter { it.fingerprint == fromFp }.map { it.copy(fingerprint = toFp) },
                actorLinks = actorLinks + actorLinks.filter { it.fingerprint == fromFp }.map { it.copy(fingerprint = toFp) },
            )
        }
    }

    private fun StoredMetadata.bookmarksOf(fingerprint: String) =
        bookmarks.filter { it.fingerprint == fingerprint }.sortedWith(compareBy({ it.position }, { it.id }))
}
