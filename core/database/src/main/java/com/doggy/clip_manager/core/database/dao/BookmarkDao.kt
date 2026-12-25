package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark WHERE fingerprint = :fingerprint ORDER BY position ASC, id ASC")
    fun observe(fingerprint: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmark ORDER BY fingerprint ASC, position ASC, id ASC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmark WHERE fingerprint = :fingerprint ORDER BY position ASC, id ASC")
    suspend fun get(fingerprint: String): List<BookmarkEntity>

    @Insert
    suspend fun insert(entity: BookmarkEntity): Long

    @Query("UPDATE bookmark SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String?)

    @Query("DELETE FROM bookmark WHERE id = :id")
    suspend fun delete(id: Long)
}
