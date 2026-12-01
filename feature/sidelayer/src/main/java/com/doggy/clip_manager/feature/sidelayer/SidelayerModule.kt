package com.doggy.clip_manager.feature.sidelayer

import android.content.Context
import android.content.pm.ApplicationInfo
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.ImagePicker
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.RootContent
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

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SidelayerModule {
    @Binds
    @IntoSet
    abstract fun filesTab(tab: FilesTab): TabExtension

    @Binds
    @IntoSet
    abstract fun trash(action: TrashRailAction): RailAction

    @Binds
    @IntoSet
    abstract fun fileOperations(host: FileOperationsHost): RootContent

    @Binds
    abstract fun imagePicker(picker: ImageGridPicker): ImagePicker

    companion object {
        @Provides
        @IntoSet
        fun videosTab(): TabExtension =
            MediaGridTab(BuiltInTab.VIDEOS, MediaKind.VIDEO, ClipIcons.Video, R.string.feature_sidelayer_tab_videos)

        @Provides
        @IntoSet
        fun audioTab(): TabExtension =
            MediaGridTab(BuiltInTab.AUDIO, MediaKind.AUDIO, ClipIcons.Audio, R.string.feature_sidelayer_tab_audio)

        @Provides
        @IntoSet
        fun imagesTab(): TabExtension =
            MediaGridTab(BuiltInTab.IMAGES, MediaKind.IMAGE, ClipIcons.Image, R.string.feature_sidelayer_tab_images)

        @Provides
        @ElementsIntoSet
        fun debugSections(@ApplicationContext context: Context, pathless: PathlessMediaDebugSection): Set<SettingsSection> =
            if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) setOf(pathless) else emptySet()
    }
}
