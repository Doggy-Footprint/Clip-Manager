package com.doggy.clip_manager.core.data.di

import com.doggy.clip_manager.core.data.operation.FileMoveObserver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

@Module
@InstallIn(SingletonComponent::class)
internal object OperationModule {
    @Provides
    fun provideTrashClock(): () -> Long = { System.currentTimeMillis() }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FileMoveModule {
    @Multibinds
    fun fileMoveObservers(): Set<FileMoveObserver>
}
