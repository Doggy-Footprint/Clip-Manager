package com.doggy.clip_manager.feature.browser

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BackupPart
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.extension.TabExtension
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class FilesTab @Inject constructor() : TabExtension {
    override val id = BuiltInTab.FILES.tabId
    override val icon: ImageVector = ClipIcons.Folder
    override val order = BuiltInTab.FILES.order

    @Composable
    override fun label() = stringResource(R.string.feature_browser_tab_files)

    @Composable
    override fun Content(modifier: Modifier) {
        BrowserScreenRoute(modifier = modifier, compact = LocalCompactSideLayer.current)
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface BrowserModule {
    @Binds
    @IntoSet
    fun filesTab(tab: FilesTab): TabExtension

    @Binds
    fun listingOptionsStore(store: SharedPreferencesListingOptionsStore): ListingOptionsStore

    @Binds
    @IntoSet
    fun batchRenameAction(action: BatchRenameAction): SelectionAction

    @Binds
    @IntoSet
    fun batchRenameHost(action: BatchRenameAction): RootContent

    @Binds
    @IntoSet
    fun addToArchiveAction(action: AddToArchiveAction): SelectionAction

    @Binds
    @IntoSet
    fun addToArchiveHost(action: AddToArchiveAction): RootContent

    @Binds
    @IntoSet
    fun pinnedFolderImport(import: PinnedFolderImport): RootContent

    @Binds
    @IntoSet
    fun listingBackup(backup: ListingBackup): BackupPart

    companion object {
        @Provides
        fun localFiles(reader: SourceReader): LocalFiles = LocalFiles(reader::localFile)

        @Provides
        fun storageAccess(@ApplicationContext context: Context): StorageAccess = StorageAccess {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        }
    }
}
