package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "file_content")
data class FileContentEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "size") val size: Long,
)
