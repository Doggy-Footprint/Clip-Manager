package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.doggy.clip_manager.core.database.model.MergeGroupEntity
import com.doggy.clip_manager.core.database.model.MergeGroupRow
import com.doggy.clip_manager.core.database.model.MergeMemberEntity
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.SMALLEST_MERGE_GROUP
import kotlinx.coroutines.flow.Flow

@Dao
abstract class MergeGroupDao {
    @Transaction
    @Query("SELECT * FROM merge_group ORDER BY id")
    abstract fun observe(): Flow<List<MergeGroupRow>>

    @Insert
    protected abstract suspend fun insert(group: MergeGroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun moveIntoGroup(members: List<MergeMemberEntity>)

    @Query("DELETE FROM merge_member WHERE fingerprint = :fingerprint")
    protected abstract suspend fun takeOut(fingerprint: String)

    @Query("DELETE FROM merge_group WHERE id = :id")
    abstract suspend fun dissolve(id: Long)

    @Query("DELETE FROM merge_group WHERE (SELECT COUNT(*) FROM merge_member WHERE group_id = merge_group.id) < $SMALLEST_MERGE_GROUP")
    abstract suspend fun dissolveSmall()

    @Transaction
    open suspend fun setGroup(kind: MediaKind, fingerprints: List<String>, replacing: Long?): Long? {
        val members = fingerprints.distinct()
        if (replacing != null) dissolve(replacing)
        val id = if (members.size < SMALLEST_MERGE_GROUP) {
            members.forEach { takeOut(it) }
            null
        } else {
            insert(MergeGroupEntity(kind = kind)).also { group ->
                moveIntoGroup(members.mapIndexed { position, fingerprint -> MergeMemberEntity(fingerprint, group, position) })
            }
        }
        dissolveSmall()
        return id
    }
}
