package com.doggy.clip_manager.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.doggy.clip_manager.core.database.dao.BookmarkDao
import com.doggy.clip_manager.core.database.dao.FavoriteDao
import com.doggy.clip_manager.core.database.dao.FileIdentityDao
import com.doggy.clip_manager.core.database.dao.MetadataTransactionDao
import com.doggy.clip_manager.core.database.dao.RecentPlaybackDao
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import com.doggy.clip_manager.core.database.model.RecentPlaybackEntity

@Database(
    entities = [RecentPlaybackEntity::class, FileIdentityEntity::class, FavoriteEntity::class, BookmarkEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class ClipDatabase : RoomDatabase() {
    abstract fun recentPlaybackDao(): RecentPlaybackDao
    abstract fun fileIdentityDao(): FileIdentityDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun metadataTransactionDao(): MetadataTransactionDao
}
