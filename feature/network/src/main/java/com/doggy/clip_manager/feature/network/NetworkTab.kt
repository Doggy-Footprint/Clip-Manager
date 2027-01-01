package com.doggy.clip_manager.feature.network

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lan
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

private const val PLACES_AFTER_THE_BUILT_IN_TABS = 4

internal class NetworkTab @Inject constructor() : TabExtension {
    override val id = "network"
    override val icon = Icons.Rounded.Lan
    override val order = BuiltInTab.entries.maxOf { it.order } + PLACES_AFTER_THE_BUILT_IN_TABS

    @Composable
    override fun label() = stringResource(R.string.feature_network_tab)

    @Composable
    override fun Content(modifier: Modifier) = NetworkRoute(modifier, compact = LocalCompactSideLayer.current)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface NetworkTabModule {
    @Binds
    @IntoSet
    fun tab(tab: NetworkTab): TabExtension
}
