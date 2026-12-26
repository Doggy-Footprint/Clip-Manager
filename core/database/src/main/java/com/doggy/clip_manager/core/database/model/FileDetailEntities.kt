package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vote")
data class VoteEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "likes") val likes: Int,
    @ColumnInfo(name = "dislikes") val dislikes: Int,
)

@Entity(tableName = "alias")
data class AliasEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "name") val name: String,
)

@Entity(tableName = "cover")
data class CoverEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "path") val path: String,
)
