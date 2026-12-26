package com.doggy.clip_manager.ui

import androidx.lifecycle.ViewModel
import com.doggy.clip_manager.core.extension.BuiltInTabOverride
import com.doggy.clip_manager.core.extension.LayerTakeover
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.TabExtension
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ExtensionsViewModel @Inject constructor(
    tabs: Set<@JvmSuppressWildcards TabExtension>,
    sections: Set<@JvmSuppressWildcards SettingsSection>,
    overrides: Set<@JvmSuppressWildcards BuiltInTabOverride>,
    railActions: Set<@JvmSuppressWildcards RailAction>,
    rootContents: Set<@JvmSuppressWildcards RootContent>,
    viewers: Set<@JvmSuppressWildcards ViewerProvider>,
    takeovers: Set<@JvmSuppressWildcards LayerTakeover>,
    selectionActions: Set<@JvmSuppressWildcards SelectionAction>,
) : ViewModel() {
    val tabs: List<TabExtension> = orderedTabExtensions(tabs)
    val tabIds: List<String> = this.tabs.map { it.id }
    val sections: List<SettingsSection> = orderedSettingsSections(sections)
    val overrides: Map<String, BuiltInTabOverride> = overridesByTabId(overrides)
    val railActions: List<RailAction> = orderedRailActions(railActions)
    val selectionActions: List<SelectionAction> = orderedSelectionActions(selectionActions)
    val rootContents: List<RootContent> = rootContents.toList()
    val takeovers: List<LayerTakeover> = takeovers.toList()
    private val viewers: Map<ViewerKind, ViewerProvider> = viewersByKind(viewers)

    fun viewerFor(request: OpenRequest?): ViewerProvider? = viewers[request?.kind ?: ViewerKind.VIDEO]
}
