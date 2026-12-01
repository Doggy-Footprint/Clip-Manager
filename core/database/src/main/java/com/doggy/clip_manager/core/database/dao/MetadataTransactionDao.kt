package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FileIdentityEntity

@Dao
abstract class MetadataTransactionDao {
    @Query("SELECT * FROM favorite WHERE fingerprint = :fingerprint")
    protected abstract suspend fun favorite(fingerprint: String): FavoriteEntity?

    @Query("SELECT * FROM bookmark WHERE fingerprint = :fingerprint ORDER BY position ASC, id ASC")
    protected abstract suspend fun bookmarks(fingerprint: String): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertFavorite(entity: FavoriteEntity)

    @Insert
    protected abstract suspend fun insertBookmark(entity: BookmarkEntity): Long

    @Query("DELETE FROM favorite WHERE fingerprint = :fingerprint")
    protected abstract suspend fun deleteFavorite(fingerprint: String)

    @Query("DELETE FROM bookmark WHERE fingerprint = :fingerprint")
    protected abstract suspend fun deleteBookmarks(fingerprint: String)

    @Query("DELETE FROM file_identity WHERE fingerprint = :fingerprint OR last_known_path = :path")
    protected abstract suspend fun deleteIdentity(fingerprint: String, path: String)

    @Upsert
    protected abstract suspend fun upsertIdentity(entity: FileIdentityEntity)

    @Transaction
    open suspend fun toggleFavorite(fingerprint: String, kind: String) {
        if (favorite(fingerprint) != null) deleteFavorite(fingerprint) else insertFavorite(FavoriteEntity(fingerprint, kind))
    }

    @Transaction
    open suspend fun rekey(oldFingerprint: String, identity: FileIdentityEntity) {
        if (oldFingerprint != identity.fingerprint) {
            copyMetadata(oldFingerprint, identity.fingerprint) { it }
            deleteFavorite(oldFingerprint)
            deleteBookmarks(oldFingerprint)
            deleteIdentity(oldFingerprint, identity.lastKnownPath)
        }
        deleteIdentity(identity.fingerprint, identity.lastKnownPath)
        upsertIdentity(identity)
    }

    @Transaction
    open suspend fun copyMetadata(fromFingerprint: String, toFingerprint: String, mapPosition: (Long) -> Long?) {
        if (fromFingerprint == toFingerprint) return
        favorite(fromFingerprint)?.let { insertFavorite(FavoriteEntity(toFingerprint, it.kind)) }
        val existing = bookmarks(toFingerprint).mapTo(mutableSetOf()) { it.position }
        for (bookmark in bookmarks(fromFingerprint)) {
            val position = mapPosition(bookmark.position) ?: continue
            if (existing.add(position)) {
                insertBookmark(BookmarkEntity(fingerprint = toFingerprint, kind = bookmark.kind, position = position))
            }
        }
    }
}
