package com.doggy.clip_manager.core.database.di

import android.content.Context
import androidx.room.Room
import com.doggy.clip_manager.core.database.ClipDatabase
import com.doggy.clip_manager.core.database.MIGRATION_1_2
import com.doggy.clip_manager.core.database.MIGRATION_2_3
import com.doggy.clip_manager.core.database.MIGRATION_3_4
import com.doggy.clip_manager.core.database.dao.ActorDao
import com.doggy.clip_manager.core.database.dao.BookmarkDao
import com.doggy.clip_manager.core.database.dao.FavoriteDao
import com.doggy.clip_manager.core.database.dao.FileIdentityDao
import com.doggy.clip_manager.core.database.dao.FileInfoDao
import com.doggy.clip_manager.core.database.dao.MergeGroupDao
import com.doggy.clip_manager.core.database.dao.MetadataSnapshotDao
import com.doggy.clip_manager.core.database.dao.MetadataTransactionDao
import com.doggy.clip_manager.core.database.dao.RecentPlaybackDao
import com.doggy.clip_manager.core.database.dao.TagDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun providesClipDatabase(@ApplicationContext context: Context): ClipDatabase =
        Room.databaseBuilder(context, ClipDatabase::class.java, "clip-database")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides
    fun providesRecentPlaybackDao(database: ClipDatabase): RecentPlaybackDao = database.recentPlaybackDao()

    @Provides
    fun providesFileIdentityDao(database: ClipDatabase): FileIdentityDao = database.fileIdentityDao()

    @Provides
    fun providesFavoriteDao(database: ClipDatabase): FavoriteDao = database.favoriteDao()

    @Provides
    fun providesBookmarkDao(database: ClipDatabase): BookmarkDao = database.bookmarkDao()

    @Provides
    fun providesTagDao(database: ClipDatabase): TagDao = database.tagDao()

    @Provides
    fun providesActorDao(database: ClipDatabase): ActorDao = database.actorDao()

    @Provides
    fun providesFileInfoDao(database: ClipDatabase): FileInfoDao = database.fileInfoDao()

    @Provides
    fun providesMergeGroupDao(database: ClipDatabase): MergeGroupDao = database.mergeGroupDao()

    @Provides
    fun providesMetadataSnapshotDao(database: ClipDatabase): MetadataSnapshotDao = database.metadataSnapshotDao()

    @Provides
    fun providesMetadataTransactionDao(database: ClipDatabase): MetadataTransactionDao =
        database.metadataTransactionDao()
}
