package com.doggy.clip_manager.core.data.di

import com.doggy.clip_manager.core.data.backup.JsonMetadataBackup
import com.doggy.clip_manager.core.data.backup.MetadataBackup
import com.doggy.clip_manager.core.data.repository.ActorRepository
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.ImageRepository
import com.doggy.clip_manager.core.data.repository.LocalFileRepository
import com.doggy.clip_manager.core.data.repository.MediaStoreImageRepository
import com.doggy.clip_manager.core.data.repository.MediaStoreStoredFileRepository
import com.doggy.clip_manager.core.data.repository.OfflineRecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.data.repository.OfflineActorRepository
import com.doggy.clip_manager.core.data.repository.OfflineFileInfoRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
import com.doggy.clip_manager.core.data.repository.OfflineMergeGroupRepository
import com.doggy.clip_manager.core.data.repository.OfflineTagRepository
import com.doggy.clip_manager.core.data.repository.StoredFileRepository
import com.doggy.clip_manager.core.data.repository.TagRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface DataModule {
    @Binds
    fun bindsFileRepository(repository: LocalFileRepository): FileRepository

    @Binds
    fun bindsImageRepository(repository: MediaStoreImageRepository): ImageRepository

    @Binds
    fun bindsStoredFileRepository(repository: MediaStoreStoredFileRepository): StoredFileRepository

    @Binds
    fun bindsRecentPlaybackRepository(repository: OfflineRecentPlaybackRepository): RecentPlaybackRepository

    @Binds
    fun bindsMediaIdentityRepository(repository: OfflineMediaIdentityRepository): MediaIdentityRepository

    @Binds
    fun bindsMediaMetadataRepository(repository: OfflineMediaMetadataRepository): MediaMetadataRepository

    @Binds
    fun bindsFileInfoRepository(repository: OfflineFileInfoRepository): FileInfoRepository

    @Binds
    fun bindsTagRepository(repository: OfflineTagRepository): TagRepository

    @Binds
    fun bindsActorRepository(repository: OfflineActorRepository): ActorRepository

    @Binds
    fun bindsMergeGroupRepository(repository: OfflineMergeGroupRepository): MergeGroupRepository

    @Binds
    fun bindsMetadataBackup(backup: JsonMetadataBackup): MetadataBackup
}
