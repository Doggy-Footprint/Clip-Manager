package com.doggy.clip_manager.feature.media_grid

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.doggy.clip_manager.core.data.operation.FileMoveObserver
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.ImagePicker
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.TabExtension
import com.doggy.clip_manager.core.model.MediaKind
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.ElementsIntoSet
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class MediaGridModule {
    @Binds
    abstract fun imagePicker(picker: ImageGridPicker): ImagePicker

    @Binds
    @IntoSet
    abstract fun settingsSection(section: GridSettingsSection): SettingsSection

    @Binds
    @IntoSet
    abstract fun mergeAction(action: MergeAction): SelectionAction

    @Binds
    @IntoSet
    abstract fun dissolveAction(action: DissolveAction): SelectionAction

    @Binds
    @IntoSet
    abstract fun backup(backup: MediaGridBackup): BackupPart

    companion object {
        @Provides
        @Singleton
        fun settingsStore(@ApplicationContext context: Context): MediaGridSettingsStore = MediaGridSettingsStore(
            PreferenceDataStoreFactory.create(corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }) {
                context.preferencesDataStoreFile("feature_media_grid")
            },
        )

        @Provides
        @IntoSet
        fun moveObserver(store: MediaGridSettingsStore): FileMoveObserver =
            FileMoveObserver { from, to -> store.update { it.followingMove(from, to) } }

        @Provides
        @IntoSet
        fun videosTab(): TabExtension =
            MediaGridTab(BuiltInTab.VIDEOS, MediaKind.VIDEO, ClipIcons.Video)

        @Provides
        @IntoSet
        fun audioTab(): TabExtension =
            MediaGridTab(BuiltInTab.AUDIO, MediaKind.AUDIO, ClipIcons.Audio)

        @Provides
        @IntoSet
        fun imagesTab(): TabExtension =
            MediaGridTab(BuiltInTab.IMAGES, MediaKind.IMAGE, ClipIcons.Image)

        @Provides
        @ElementsIntoSet
        fun debugSections(@ApplicationContext context: Context, pathless: PathlessMediaDebugSection): Set<SettingsSection> =
            if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) setOf(pathless) else emptySet()
    }
}
