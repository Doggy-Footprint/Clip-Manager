package com.doggy.clip_manager.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.doggy.clip_manager.core.model.Favorite
import com.doggy.clip_manager.core.model.MediaKind

@Entity(tableName = "favorite")
data class FavoriteEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(name = "kind") val kind: String,
)

fun FavoriteEntity.asExternalModel() = Favorite(fingerprint, MediaKind.valueOf(kind))
