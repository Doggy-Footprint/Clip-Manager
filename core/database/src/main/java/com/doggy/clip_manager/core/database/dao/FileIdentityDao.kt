package com.doggy.clip_manager.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.doggy.clip_manager.core.database.model.FileIdentityEntity

@Dao
interface FileIdentityDao {
    @Query("SELECT * FROM file_identity WHERE last_known_path = :path")
    suspend fun getByPath(path: String): FileIdentityEntity?

    @Query("SELECT * FROM file_identity WHERE fingerprint = :fingerprint")
    suspend fun getByFingerprint(fingerprint: String): FileIdentityEntity?

    @Upsert
    suspend fun upsert(entity: FileIdentityEntity)

    @Query("DELETE FROM file_identity WHERE last_known_path = :path")
    suspend fun deleteByPath(path: String)

    @Query("DELETE FROM file_identity WHERE fingerprint = :fingerprint")
    suspend fun deleteByFingerprint(fingerprint: String)
}
