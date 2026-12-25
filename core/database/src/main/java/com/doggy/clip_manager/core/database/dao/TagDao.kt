package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.doggy.clip_manager.core.database.model.FileTagEntity
import com.doggy.clip_manager.core.database.model.TagEntity
import com.doggy.clip_manager.core.database.model.TagUseRow
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TagDao {
    @Query(
        "SELECT tag.*, (SELECT COUNT(*) FROM file_tag WHERE tag_id = tag.id) AS use_count FROM tag WHERE kind = :kind " +
            "ORDER BY starred DESC, use_count DESC, match_key ASC, gender ASC",
    )
    abstract fun observe(kind: MediaKind): Flow<List<TagUseRow>>

    @Query("SELECT * FROM tag WHERE id = :id")
    protected abstract suspend fun get(id: Long): TagEntity?

    @Query("SELECT * FROM tag WHERE kind = :kind AND gender = :gender AND match_key = :matchKey")
    protected abstract suspend fun find(kind: MediaKind, gender: TagGender, matchKey: String): TagEntity?

    @Insert
    protected abstract suspend fun insert(tag: TagEntity): Long

    @Update
    protected abstract suspend fun update(tag: TagEntity)

    @Query("UPDATE tag SET starred = :starred WHERE id = :id")
    abstract suspend fun setStarred(id: Long, starred: Boolean)

    @Query("DELETE FROM tag WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("INSERT OR IGNORE INTO file_tag (fingerprint, tag_id) SELECT :fingerprint, id FROM tag WHERE id = :tagId")
    protected abstract suspend fun link(fingerprint: String, tagId: Long)

    @Query("INSERT OR IGNORE INTO file_tag (fingerprint, tag_id) SELECT fingerprint, :to FROM file_tag WHERE tag_id = :from")
    protected abstract suspend fun copyLinks(from: Long, to: Long)

    @Delete
    protected abstract suspend fun unlink(links: List<FileTagEntity>)

    @Transaction
    open suspend fun findOrCreate(tag: TagEntity): TagEntity =
        find(tag.kind, tag.gender, tag.matchKey) ?: tag.copy(id = insert(tag))

    @Transaction
    open suspend fun rename(id: Long, name: String, matchKey: String) {
        val renamed = get(id) ?: return
        val absorbed = find(renamed.kind, renamed.gender, matchKey)?.takeIf { it.id != id }
        if (absorbed != null) {
            copyLinks(from = absorbed.id, to = id)
            delete(absorbed.id)
        }
        update(renamed.copy(name = name, matchKey = matchKey, starred = renamed.starred || absorbed?.starred == true))
    }

    @Transaction
    open suspend fun attach(fingerprints: Collection<String>, tagIds: Collection<Long>) {
        for (fingerprint in fingerprints) for (tagId in tagIds) link(fingerprint, tagId)
    }

    suspend fun detach(fingerprints: Collection<String>, tagIds: Collection<Long>) =
        unlink(fingerprints.flatMap { fingerprint -> tagIds.map { FileTagEntity(fingerprint, it) } })
}
