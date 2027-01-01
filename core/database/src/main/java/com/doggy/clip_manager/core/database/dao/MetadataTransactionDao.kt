package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.database.FingerprintTable
import com.doggy.clip_manager.core.database.PathTable
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FileContentEntity
import com.doggy.clip_manager.core.database.model.FileIdentityEntity

private class ContentChange(val path: String, val from: String, val to: String)

@Dao
abstract class MetadataTransactionDao(private val database: ClipDatabase) {
    @Query("SELECT COUNT(*) FROM favorite WHERE fingerprint = :fingerprint")
    protected abstract suspend fun favoriteCount(fingerprint: String): Int

    @Query("SELECT fingerprint FROM file_identity WHERE path = :path")
    protected abstract suspend fun fingerprintAt(path: String): String?

    @Query("SELECT path FROM file_identity WHERE fingerprint = :fingerprint")
    protected abstract suspend fun pathsOf(fingerprint: String): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertContents(contents: List<FileContentEntity>)

    @Upsert
    protected abstract suspend fun upsertIdentities(identities: List<FileIdentityEntity>)

    @Query("DELETE FROM file_identity WHERE path = :path")
    protected abstract suspend fun forgetPath(path: String)

    @Query("DELETE FROM file_identity WHERE path = :path OR (path > :path || '/' AND path < :path || '0')")
    protected abstract suspend fun forgetPathAndBelow(path: String)

    @Query("DELETE FROM file_identity WHERE fingerprint = :fingerprint")
    protected abstract suspend fun forgetPathsOf(fingerprint: String)

    @Query("DELETE FROM file_content WHERE fingerprint = :fingerprint")
    protected abstract suspend fun forgetContent(fingerprint: String)

    @Query("UPDATE recent_playback SET fingerprint = :to WHERE fingerprint = :from AND path = :path")
    protected abstract suspend fun rekeyRecent(path: String, from: String, to: String)

    @Query("UPDATE recent_playback SET fingerprint = :to WHERE fingerprint = :from")
    protected abstract suspend fun rekeyRecents(from: String, to: String)

    private fun execute(sql: String, vararg values: String) =
        database.openHelper.writableDatabase.execSQL(sql, arrayOf(*values))

    @Transaction
    open suspend fun toggleFavorite(fingerprint: String, kind: String) {
        val favorite = listOf(FavoriteEntity(fingerprint, kind))
        if (favoriteCount(fingerprint) > 0) database.favoriteDao().delete(favorite) else database.favoriteDao().insert(favorite)
    }

    @Transaction
    open suspend fun record(identities: List<FileIdentityEntity>, isLive: (String) -> Boolean) {
        val changes = identities.mapNotNull { identity ->
            fingerprintAt(identity.path)
                ?.takeIf { it != identity.fingerprint }
                ?.let { ContentChange(identity.path, from = it, to = identity.fingerprint) }
        }
        insertContents(identities.map { FileContentEntity(it.fingerprint, it.size) })
        upsertIdentities(identities)
        for (change in changes) {
            FingerprintTable.entries.forEach { execute(it.copy, change.from, change.to) }
            rekeyRecent(change.path, change.from, change.to)
        }
        changes.distinctBy { it.from }.filter { pathsOf(it.from).none(isLive) }.forEach { leaveBehind(it.from, it.to) }
        if (changes.isNotEmpty()) database.mergeGroupDao().dissolveSmall()
        forgetMissingCopies(identities, isLive)
    }

    private suspend fun leaveBehind(content: String, newContent: String) {
        FingerprintTable.entries.forEach { execute(it.clear, content) }
        rekeyRecents(content, newContent)
        forgetPathsOf(content)
        forgetContent(content)
    }

    private suspend fun forgetMissingCopies(identities: List<FileIdentityEntity>, isLive: (String) -> Boolean) {
        val recorded = identities.mapTo(mutableSetOf()) { it.path }
        for (fingerprint in identities.mapTo(mutableSetOf()) { it.fingerprint }) {
            pathsOf(fingerprint).filterNot { it in recorded || isLive(it) }.forEach { forgetPath(it) }
        }
    }

    @Transaction
    open suspend fun movePaths(from: String, to: String) {
        if (from != to) PathTable.entries.forEach { execute(it.move, from, to) }
    }

    @Transaction
    open suspend fun forgetPaths(paths: Collection<String>) = paths.forEach { forgetPathAndBelow(it) }

    @Transaction
    open suspend fun copyMetadata(fromFingerprint: String, toFingerprint: String, mapPosition: (Long) -> Long?) {
        if (fromFingerprint == toFingerprint) return
        FingerprintTable.entries.filter { it.carriedToEdits }.forEach { execute(it.copy, fromFingerprint, toFingerprint) }
        val bookmarks = database.bookmarkDao()
        val taken = bookmarks.get(toFingerprint).mapTo(mutableSetOf()) { it.position }
        for (bookmark in bookmarks.get(fromFingerprint)) {
            val position = mapPosition(bookmark.position) ?: continue
            if (taken.add(position)) bookmarks.insert(bookmark.copy(id = 0, fingerprint = toFingerprint, position = position))
        }
    }
}
