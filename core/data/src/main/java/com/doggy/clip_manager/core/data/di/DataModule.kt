package com.doggy.clip_manager.core.data.di

import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.ImageRepository
import com.doggy.clip_manager.core.data.repository.LocalFileRepository
import com.doggy.clip_manager.core.data.repository.MediaStoreImageRepository
import com.doggy.clip_manager.core.data.repository.OfflineRecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.RecentPlaybackRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import com.doggy.clip_manager.core.data.repository.OfflineMediaMetadataRepository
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
    fun bindsRecentPlaybackRepository(repository: OfflineRecentPlaybackRepository): RecentPlaybackRepository

    @Binds
    fun bindsMediaIdentityRepository(repository: OfflineMediaIdentityRepository): MediaIdentityRepository

    @Binds
    fun bindsMediaMetadataRepository(repository: OfflineMediaMetadataRepository): MediaMetadataRepository
}
