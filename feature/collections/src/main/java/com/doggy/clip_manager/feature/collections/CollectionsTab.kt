package com.doggy.clip_manager.feature.collections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CollectionsBookmark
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

internal class CollectionsTab @Inject constructor() : TabExtension {
    override val id = "collections"
    override val icon = Icons.Rounded.CollectionsBookmark
    override val order = BuiltInTab.entries.maxOf { it.order } + 2

    @Composable
    override fun label() = stringResource(R.string.feature_collections_tab)

    @Composable
    override fun Content(modifier: Modifier) = CollectionsRoute(modifier, compact = LocalCompactSideLayer.current)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface CollectionsModule {
    @Binds
    @IntoSet
    fun tab(tab: CollectionsTab): TabExtension
}
