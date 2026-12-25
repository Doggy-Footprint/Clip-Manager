package com.doggy.clip_manager.core.data.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.doggy.clip_manager.core.data.operation.FileMoveObserver
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsModule {
    @Provides
    @Singleton
    fun provideAppSettingsRepository(@ApplicationContext context: Context): DataStoreAppSettingsRepository =
        DataStoreAppSettingsRepository(
            PreferenceDataStoreFactory.create(corruptionHandler = emptyWhenCorrupted) { context.preferencesDataStoreFile("app_settings") },
        )
}

@Module
@InstallIn(SingletonComponent::class)
internal interface SettingsBindings {
    @Binds
    fun appSettings(repository: DataStoreAppSettingsRepository): AppSettingsRepository

    @Binds
    @IntoSet
    fun voiceFoldersThatMove(repository: DataStoreAppSettingsRepository): FileMoveObserver
}
