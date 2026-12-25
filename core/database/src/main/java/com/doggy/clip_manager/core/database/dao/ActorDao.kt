package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.doggy.clip_manager.core.database.model.ActorEntity
import com.doggy.clip_manager.core.database.model.ActorUseRow
import com.doggy.clip_manager.core.database.model.FileActorEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ActorDao {
    @Query(
        "SELECT actor.*, (SELECT COUNT(*) FROM file_actor WHERE actor_id = actor.id) AS use_count FROM actor " +
            "ORDER BY use_count DESC, match_key ASC",
    )
    abstract fun observe(): Flow<List<ActorUseRow>>

    @Query("SELECT * FROM actor WHERE id = :id")
    protected abstract suspend fun get(id: Long): ActorEntity?

    @Query("SELECT * FROM actor WHERE match_key = :matchKey")
    protected abstract suspend fun find(matchKey: String): ActorEntity?

    @Insert
    protected abstract suspend fun insert(actor: ActorEntity): Long

    @Update
    protected abstract suspend fun update(actor: ActorEntity)

    @Query("DELETE FROM actor WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("INSERT OR IGNORE INTO file_actor (fingerprint, actor_id) SELECT :fingerprint, id FROM actor WHERE id = :actorId")
    protected abstract suspend fun link(fingerprint: String, actorId: Long)

    @Query("INSERT OR IGNORE INTO file_actor (fingerprint, actor_id) SELECT fingerprint, :to FROM file_actor WHERE actor_id = :from")
    protected abstract suspend fun copyLinks(from: Long, to: Long)

    @Delete
    protected abstract suspend fun unlink(links: List<FileActorEntity>)

    @Transaction
    open suspend fun findOrCreate(actor: ActorEntity): ActorEntity = find(actor.matchKey) ?: actor.copy(id = insert(actor))

    @Transaction
    open suspend fun rename(id: Long, name: String, matchKey: String) {
        val renamed = get(id) ?: return
        val absorbed = find(matchKey)?.takeIf { it.id != id }
        if (absorbed != null) {
            copyLinks(from = absorbed.id, to = id)
            delete(absorbed.id)
        }
        update(renamed.copy(name = name, matchKey = matchKey))
    }

    @Transaction
    open suspend fun attach(fingerprints: Collection<String>, actorIds: Collection<Long>) {
        for (fingerprint in fingerprints) for (actorId in actorIds) link(fingerprint, actorId)
    }

    suspend fun detach(fingerprints: Collection<String>, actorIds: Collection<Long>) =
        unlink(fingerprints.flatMap { fingerprint -> actorIds.map { FileActorEntity(fingerprint, it) } })
}
