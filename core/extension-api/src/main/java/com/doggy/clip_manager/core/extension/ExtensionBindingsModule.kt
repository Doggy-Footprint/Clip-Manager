package com.doggy.clip_manager.core.extension

import dagger.BindsOptionalOf
import dagger.Module
import dagger.multibindings.Multibinds
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ExtensionBindingsModule {
    @Multibinds
    abstract fun tabs(): Set<TabExtension>

    @Multibinds
    abstract fun sections(): Set<SettingsSection>

    @Multibinds
    abstract fun overrides(): Set<BuiltInTabOverride>

    @Multibinds
    abstract fun railActions(): Set<RailAction>

    @Multibinds
    abstract fun selectionActions(): Set<SelectionAction>

    @Multibinds
    abstract fun rootContents(): Set<RootContent>

    @Multibinds
    abstract fun viewers(): Set<ViewerProvider>

    @Multibinds
    abstract fun takeovers(): Set<LayerTakeover>

    @Multibinds
    abstract fun backupParts(): Set<BackupPart>

    @BindsOptionalOf
    abstract fun fileInfoEditor(): FileInfoEditor
}
