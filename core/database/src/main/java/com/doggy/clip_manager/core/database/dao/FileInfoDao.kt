package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.doggy.clip_manager.core.database.model.AliasEntity
import com.doggy.clip_manager.core.database.model.ArchivedInfoRow
import com.doggy.clip_manager.core.database.model.CoverEntity
import com.doggy.clip_manager.core.database.model.FileInfoRow
import com.doggy.clip_manager.core.database.model.PathInfoRow
import com.doggy.clip_manager.core.model.VoteSide
import kotlinx.coroutines.flow.Flow

private const val DETAILS =
    "favorite.fingerprint IS NOT NULL AS favorite, alias.name AS alias, " +
        "COALESCE(vote.likes, 0) AS likes, COALESCE(vote.dislikes, 0) AS dislikes, " +
        "cover.path AS cover_path, merge_member.group_id AS group_id"

private const val DETAIL_JOINS =
    "LEFT JOIN favorite ON favorite.fingerprint = file.fingerprint " +
        "LEFT JOIN alias ON alias.fingerprint = file.fingerprint " +
        "LEFT JOIN vote ON vote.fingerprint = file.fingerprint " +
        "LEFT JOIN cover ON cover.fingerprint = file.fingerprint " +
        "LEFT JOIN merge_member ON merge_member.fingerprint = file.fingerprint"

private const val FAVORITES_IN_ARCHIVES =
    "SELECT archive.path AS archive_path, entry.entry_path AS entry_path, entry.entry_key AS fingerprint " +
        "FROM archive_entry AS entry JOIN file_identity AS archive ON archive.fingerprint = entry.fingerprint " +
        "WHERE entry.entry_key IN (SELECT fingerprint FROM favorite)"

@Dao
abstract class FileInfoDao {
    @Transaction
    @Query("SELECT file.path AS path, file.fingerprint AS fingerprint, $DETAILS FROM file_identity AS file $DETAIL_JOINS")
    abstract fun observeByPath(): Flow<List<PathInfoRow>>

    @Transaction
    @Query("SELECT file.fingerprint AS fingerprint, $DETAILS FROM (SELECT :fingerprint AS fingerprint) AS file $DETAIL_JOINS")
    abstract fun observe(fingerprint: String): Flow<FileInfoRow>

    @Transaction
    @Query("SELECT file.archive_path, file.entry_path, file.fingerprint AS fingerprint, $DETAILS FROM ($FAVORITES_IN_ARCHIVES) AS file $DETAIL_JOINS")
    abstract fun observeFavoritesInArchives(): Flow<List<ArchivedInfoRow>>

    @Query(
        "INSERT OR REPLACE INTO archive_entry (fingerprint, entry_path, entry_key) SELECT :archive, :path, :key WHERE NOT EXISTS " +
            "(SELECT 1 FROM archive_entry WHERE fingerprint = :archive AND entry_path = :path AND entry_key = :key)",
    )
    abstract suspend fun rememberInArchive(archive: String, path: String, key: String)

    @Query("INSERT OR IGNORE INTO vote (fingerprint, likes, dislikes) VALUES (:fingerprint, 0, 0)")
    protected abstract suspend fun ensureVote(fingerprint: String)

    @Query("UPDATE vote SET likes = MAX(0, likes + :delta) WHERE fingerprint = :fingerprint")
    protected abstract suspend fun addLikes(fingerprint: String, delta: Int)

    @Query("UPDATE vote SET dislikes = MAX(0, dislikes + :delta) WHERE fingerprint = :fingerprint")
    protected abstract suspend fun addDislikes(fingerprint: String, delta: Int)

    @Query("DELETE FROM vote WHERE likes = 0 AND dislikes = 0")
    protected abstract suspend fun dropEmptyVotes()

    @Transaction
    open suspend fun vote(fingerprints: Collection<String>, side: VoteSide, delta: Int) {
        for (fingerprint in fingerprints) {
            ensureVote(fingerprint)
            when (side) {
                VoteSide.LIKE -> addLikes(fingerprint, delta)
                VoteSide.DISLIKE -> addDislikes(fingerprint, delta)
            }
        }
        dropEmptyVotes()
    }

    @Upsert
    abstract suspend fun setAlias(alias: AliasEntity)

    @Query("DELETE FROM alias WHERE fingerprint = :fingerprint")
    abstract suspend fun clearAlias(fingerprint: String)

    @Upsert
    abstract suspend fun setCover(cover: CoverEntity)

    @Query("DELETE FROM cover WHERE fingerprint = :fingerprint")
    abstract suspend fun clearCover(fingerprint: String)
}
