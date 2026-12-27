package com.doggy.clip_manager.core.database.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_folder")
data class FavoriteFolderEntity(@PrimaryKey val path: String)
