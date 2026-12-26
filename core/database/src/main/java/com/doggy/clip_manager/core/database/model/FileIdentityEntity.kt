package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "file_identity", indices = [Index(value = ["fingerprint"])])
data class FileIdentityEntity(
    @PrimaryKey val path: String,
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "size") val size: Long,
    @ColumnInfo(name = "mtime_ms") val mtimeMs: Long,
)
