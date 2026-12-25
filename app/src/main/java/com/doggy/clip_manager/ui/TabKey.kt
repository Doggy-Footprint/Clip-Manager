package com.doggy.clip_manager.ui

import androidx.compose.runtime.saveable.Saver
import com.doggy.clip_manager.core.extension.BuiltInTabOverride
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.TabExtension
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind

sealed interface TabKey {
    data class Tab(val id: String) : TabKey

    data object Settings : TabKey
}

val TabKeySaver: Saver<TabKey, String> = Saver(
    save = { key ->
        when (key) {
            is TabKey.Tab -> "tab:${key.id}"
            TabKey.Settings -> "settings"
        }
    },
    restore = { encoded -> if (encoded == "settings") TabKey.Settings else TabKey.Tab(encoded.removePrefix("tab:")) },
)

fun orderedTabExtensions(set: Set<TabExtension>): List<TabExtension> =
    set.sortedWith(compareBy({ it.order }, { it.id }))

fun orderedSettingsSections(set: Set<SettingsSection>): List<SettingsSection> =
    set.sortedWith(compareBy({ it.order }, { it.id }))

fun orderedRailActions(set: Set<RailAction>): List<RailAction> =
    set.sortedWith(compareBy({ it.order }, { it.id }))

fun orderedSelectionActions(set: Set<SelectionAction>): List<SelectionAction> =
    set.sortedWith(compareBy({ it.order }, { it.id }))

fun overridesByTabId(set: Set<BuiltInTabOverride>): Map<String, BuiltInTabOverride> {
    val result = mutableMapOf<String, BuiltInTabOverride>()
    for (override in set) {
        if (result.containsKey(override.target.tabId)) {
            error("Duplicate BuiltInTabOverride for target ${override.target}")
        }
        result[override.target.tabId] = override
    }
    return result
}

fun viewersByKind(set: Set<ViewerProvider>): Map<ViewerKind, ViewerProvider> {
    val result = mutableMapOf<ViewerKind, ViewerProvider>()
    for (viewer in set) {
        for (kind in viewer.kinds) {
            result[kind]?.let { error("ViewerKind.$kind is declared by both ${it.javaClass.name} and ${viewer.javaClass.name}") }
            result[kind] = viewer
        }
    }
    return result
}

fun firstTabKey(tabIds: List<String>): TabKey = tabIds.firstOrNull()?.let(TabKey::Tab) ?: TabKey.Settings

fun startTabKey(lastTabId: String?, tabIds: List<String>): TabKey =
    if (lastTabId == null) firstTabKey(tabIds) else resolveTabKey(TabKey.Tab(lastTabId), tabIds)

fun resolveTabKey(key: TabKey, tabIds: List<String>): TabKey =
    if (key is TabKey.Tab && key.id !in tabIds) firstTabKey(tabIds) else key
