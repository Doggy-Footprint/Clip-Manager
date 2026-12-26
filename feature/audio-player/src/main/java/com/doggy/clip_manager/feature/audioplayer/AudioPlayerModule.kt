package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.doggy.clip_manager.core.data.media.MediaSource
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.ViewerProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface AudioPlayerModule {
    @Binds
    @IntoSet
    fun viewer(viewer: AudioViewer): ViewerProvider

    @Binds
    @IntoSet
    fun miniPlayer(miniPlayer: MiniPlayer): RootContent

    @Binds
    @IntoSet
    fun backup(settings: AudioPlayerSettings): BackupPart

    @Binds
    @IntoSet
    fun voiceArchives(source: VoiceArchiveSource): MediaSource

    @Binds
    @IntoSet
    fun voiceFolders(section: VoiceFolderSection): SettingsSection

    companion object {
        @Provides
        @Singleton
        fun settings(@ApplicationContext context: Context): AudioPlayerSettings = AudioPlayerSettings(
            PreferenceDataStoreFactory.create(corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }) {
                context.preferencesDataStoreFile("audio_player_settings")
            },
        )
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface PlaybackServiceEntryPoint {
    fun playback(): AudioPlayback

    fun floatingPlayer(): FloatingPlayer
}
