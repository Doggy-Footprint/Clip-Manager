package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.ListingOptions

class InMemoryListingOptionsStore(var stored: ListingOptions = ListingOptions()) : ListingOptionsStore {
    override fun load(): ListingOptions = stored

    override fun save(options: ListingOptions) {
        stored = options
    }
}
