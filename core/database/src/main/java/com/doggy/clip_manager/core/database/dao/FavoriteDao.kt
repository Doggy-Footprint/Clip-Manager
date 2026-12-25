package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FavoriteFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT COUNT(*) > 0 FROM favorite WHERE fingerprint = :fingerprint")
    fun observeIsFavorite(fingerprint: String): Flow<Boolean>

    @Query("SELECT * FROM favorite")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entities: List<FavoriteEntity>)

    @Delete
    suspend fun delete(entities: List<FavoriteEntity>)

    @Query("SELECT path FROM favorite_folder ORDER BY path")
    fun observeFolders(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: FavoriteFolderEntity)

    @Delete
    suspend fun deleteFolder(folder: FavoriteFolderEntity)
}
