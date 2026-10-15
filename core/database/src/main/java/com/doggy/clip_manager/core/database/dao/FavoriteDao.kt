package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT COUNT(*) > 0 FROM favorite WHERE fingerprint = :fingerprint")
    fun observeIsFavorite(fingerprint: String): Flow<Boolean>

    @Query("SELECT * FROM favorite")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorite WHERE fingerprint = :fingerprint")
    suspend fun get(fingerprint: String): FavoriteEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: FavoriteEntity)

    @Query("DELETE FROM favorite WHERE fingerprint = :fingerprint")
    suspend fun delete(fingerprint: String)
}
