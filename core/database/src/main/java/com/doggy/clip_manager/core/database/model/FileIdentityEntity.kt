package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "file_identity", indices = [Index(value = ["last_known_path"], unique = true)])
data class FileIdentityEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "last_known_path") val lastKnownPath: String,
    @ColumnInfo(name = "size") val size: Long,
    @ColumnInfo(name = "mtime_ms") val mtimeMs: Long,
)
