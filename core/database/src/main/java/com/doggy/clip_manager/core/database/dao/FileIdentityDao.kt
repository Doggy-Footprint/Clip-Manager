package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import com.doggy.clip_manager.core.database.model.FileIdentityEntity

@Dao
interface FileIdentityDao {
    @Query("SELECT * FROM file_identity WHERE path = :path")
    suspend fun getByPath(path: String): FileIdentityEntity?

    @Query("SELECT * FROM file_identity WHERE path IN (:paths)")
    suspend fun getByPaths(paths: List<String>): List<FileIdentityEntity>

    @Query("SELECT DISTINCT size FROM file_content")
    suspend fun knownSizes(): List<Long>
}
