package com.doggy.clip_manager.ui

import androidx.compose.runtime.saveable.Saver
import com.doggy.clip_manager.core.extension.BuiltInTabOverride
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.TabExtension
import com.doggy.clip_manager.core.extension.ViewerProvider
import com.doggy.clip_manager.core.model.ViewerKind

sealed interface TabKey {
    data class Tab(val id: String) : TabKey

    data object Settings : TabKey
}

// rememberSaveable cannot store a plain sealed interface directly, so TabKey is encoded to a
// single restorable String instead of introducing Parcelable/Serializable on the extension API.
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

/** Overrides keyed by the id of the tab they replace. */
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

/** Viewers keyed by each kind they declare. Two viewers that declare one kind fail here. */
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

/** The first tab, or the settings page when no feature contributes a tab. */
fun firstTabKey(tabIds: List<String>): TabKey = tabIds.firstOrNull()?.let(TabKey::Tab) ?: TabKey.Settings

/** A saved tab whose contribution is gone falls back to the first tab. */
fun resolveTabKey(key: TabKey, tabIds: List<String>): TabKey =
    if (key is TabKey.Tab && key.id !in tabIds) firstTabKey(tabIds) else key
