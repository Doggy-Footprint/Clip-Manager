package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.ListingOptions

class InMemoryListingOptionsStore(
    var stored: ListingOptions = ListingOptions(),
    var layout: EntryLayout = EntryLayout.LIST,
) : ListingOptionsStore {
    override fun load(): ListingOptions = stored

    override fun save(options: ListingOptions) {
        stored = options
    }

    override fun loadLayout(): EntryLayout = layout

    override fun saveLayout(layout: EntryLayout) {
        this.layout = layout
    }
}
