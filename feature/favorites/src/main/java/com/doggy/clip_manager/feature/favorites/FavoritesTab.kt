package com.doggy.clip_manager.feature.favorites

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.TabExtension
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

internal class FavoritesTab @Inject constructor() : TabExtension {
    override val id = "favorites"
    override val icon = ClipIcons.Favorite
    override val order = BuiltInTab.entries.maxOf { it.order } + 1

    @Composable
    override fun label() = stringResource(R.string.feature_favorites_tab)

    @Composable
    override fun Content(modifier: Modifier) = FavoritesRoute(modifier, compact = LocalCompactSideLayer.current)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FavoritesModule {
    @Binds
    @IntoSet
    fun tab(tab: FavoritesTab): TabExtension
}
