package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.MediaKind

@Entity(tableName = "bookmark", indices = [Index(value = ["fingerprint"])])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "fingerprint") val fingerprint: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "position") val position: Long,
    @ColumnInfo(name = "name") val name: String? = null,
)

fun BookmarkEntity.asExternalModel() = Bookmark(id, fingerprint, MediaKind.valueOf(kind), position, name)
