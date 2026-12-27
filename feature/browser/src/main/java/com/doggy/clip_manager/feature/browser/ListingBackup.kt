package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import com.doggy.clip_manager.core.extension.BackupPart
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject

@Serializable
private data class ListingSettings(
    val sort: SortKey = ListingOptions().sort,
    val descending: Boolean = ListingOptions().descending,
    val showHidden: Boolean = ListingOptions().showHidden,
    val layout: EntryLayout = EntryLayout.LIST,
)

internal class ListingBackup @Inject constructor(private val store: ListingOptionsStore) : BackupPart {
    override val id = "browser"

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override suspend fun export(): String {
        val options = store.load()
        return json.encodeToString(ListingSettings(options.sort, options.descending, options.showHidden, store.loadLayout()))
    }

    override suspend fun import(content: String) {
        val settings = json.decodeFromString<ListingSettings>(content)
        store.save(ListingOptions(settings.sort, settings.descending, settings.showHidden))
        store.saveLayout(settings.layout)
    }
}
