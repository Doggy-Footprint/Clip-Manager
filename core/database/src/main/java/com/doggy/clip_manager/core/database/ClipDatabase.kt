package com.doggy.clip_manager.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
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
import com.doggy.clip_manager.core.database.model.ActorEntity
import com.doggy.clip_manager.core.database.model.AliasEntity
import com.doggy.clip_manager.core.database.model.ArchiveEntryEntity
import com.doggy.clip_manager.core.database.model.BookmarkEntity
import com.doggy.clip_manager.core.database.model.CoverEntity
import com.doggy.clip_manager.core.database.model.FavoriteEntity
import com.doggy.clip_manager.core.database.model.FavoriteFolderEntity
import com.doggy.clip_manager.core.database.model.FileActorEntity
import com.doggy.clip_manager.core.database.model.FileContentEntity
import com.doggy.clip_manager.core.database.model.FileIdentityEntity
import com.doggy.clip_manager.core.database.model.FileTagEntity
import com.doggy.clip_manager.core.database.model.MergeGroupEntity
import com.doggy.clip_manager.core.database.model.MergeMemberEntity
import com.doggy.clip_manager.core.database.model.RecentPlaybackEntity
import com.doggy.clip_manager.core.database.model.TagEntity
import com.doggy.clip_manager.core.database.model.VoteEntity

@Database(
    entities = [
        RecentPlaybackEntity::class,
        FileContentEntity::class,
        FileIdentityEntity::class,
        FavoriteEntity::class,
        FavoriteFolderEntity::class,
        BookmarkEntity::class,
        TagEntity::class,
        FileTagEntity::class,
        ActorEntity::class,
        FileActorEntity::class,
        VoteEntity::class,
        AliasEntity::class,
        CoverEntity::class,
        MergeGroupEntity::class,
        MergeMemberEntity::class,
        ArchiveEntryEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class ClipDatabase : RoomDatabase() {
    abstract fun recentPlaybackDao(): RecentPlaybackDao
    abstract fun fileIdentityDao(): FileIdentityDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun tagDao(): TagDao
    abstract fun actorDao(): ActorDao
    abstract fun fileInfoDao(): FileInfoDao
    abstract fun mergeGroupDao(): MergeGroupDao
    abstract fun metadataTransactionDao(): MetadataTransactionDao
    abstract fun metadataSnapshotDao(): MetadataSnapshotDao
}
