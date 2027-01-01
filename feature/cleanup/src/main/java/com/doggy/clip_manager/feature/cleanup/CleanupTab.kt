package com.doggy.clip_manager.feature.cleanup

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.TabExtension
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class CleanupTab @Inject constructor() : TabExtension {
    override val id = "cleanup"
    override val icon = Icons.Rounded.CleaningServices
    override val order = BuiltInTab.entries.maxOf { it.order } + 3

    @Composable
    override fun label() = stringResource(R.string.feature_cleanup_tab)

    @Composable
    override fun Content(modifier: Modifier) = CleanupRoute(modifier, compact = LocalCompactSideLayer.current)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface CleanupModule {
    @Binds
    @IntoSet
    fun tab(tab: CleanupTab): TabExtension
}
