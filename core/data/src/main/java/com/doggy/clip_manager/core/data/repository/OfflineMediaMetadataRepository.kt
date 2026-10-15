package com.doggy.clip_manager.core.data.repository

import com.doggy.clip_manager.core.database.dao.BookmarkDao
import com.doggy.clip_manager.core.database.dao.FavoriteDao
import com.doggy.clip_manager.core.database.dao.MetadataTransactionDao
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.asExternalModel
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

internal class OfflineMediaMetadataRepository @Inject constructor(
    private val favorites: FavoriteDao,
    private val bookmarks: BookmarkDao,
    private val transactions: MetadataTransactionDao,
) : MediaMetadataRepository {
    override fun observeFavorite(fp: String): Flow<Boolean> = favorites.observeIsFavorite(fp)

    override suspend fun toggleFavorite(fp: String, kind: MediaKind) = transactions.toggleFavorite(fp, kind.name)

    override fun observeBookmarks(fp: String): Flow<List<Bookmark>> =
        bookmarks.observe(fp).map { list -> list.map { it.asExternalModel() } }

    override suspend fun addBookmark(fp: String, kind: MediaKind, position: Long): Long =
        bookmarks.insert(BookmarkEntity(fingerprint = fp, kind = kind.name, position = position))

    override suspend fun removeBookmark(id: Long) = bookmarks.delete(id)

    override fun observeAllFavorites(): Flow<List<Favorite>> =
        favorites.observeAll().map { list -> list.map { it.asExternalModel() } }

    override fun observeAllBookmarks(): Flow<List<Bookmark>> =
        bookmarks.observeAll().map { list -> list.map { it.asExternalModel() } }

    override suspend fun copyTo(fromFp: String, toFp: String, mapPosition: (Long) -> Long?) =
        transactions.copyMetadata(fromFp, toFp, mapPosition)
}
