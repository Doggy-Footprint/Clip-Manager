package com.doggy.clip_manager.feature.browser

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.TabExtension
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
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
        val navigator = LocalExtensionNavigator.current
        BrowserScreenRoute(
            onOpenVideo = { navigator.open(OpenRequest.Video(it)) },
            onOpenViewer = { navigator.open(OpenRequest.File(it)) },
            selectedPath = navigator.openState.video,
            compact = LocalCompactSideLayer.current,
            modifier = modifier,
        )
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
}
