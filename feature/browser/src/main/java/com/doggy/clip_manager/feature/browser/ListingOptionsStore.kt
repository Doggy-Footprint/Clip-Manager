package com.doggy.clip_manager.feature.browser

import android.content.Context
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

interface ListingOptionsStore {
    fun load(): ListingOptions
    fun save(options: ListingOptions)
}

internal class SharedPreferencesListingOptionsStore @Inject constructor(
    @ApplicationContext context: Context,
) : ListingOptionsStore {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): ListingOptions {
        val defaults = ListingOptions()
        val storedSort = prefs.getString(KEY_SORT, null)
        return ListingOptions(
            sort = SortKey.entries.firstOrNull { it.name == storedSort } ?: defaults.sort,
            descending = prefs.getBoolean(KEY_DESCENDING, defaults.descending),
        )
    }

    override fun save(options: ListingOptions) {
        prefs.edit()
            .putString(KEY_SORT, options.sort.name)
            .putBoolean(KEY_DESCENDING, options.descending)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "feature_browser_listing"
        const val KEY_SORT = "sort"
        const val KEY_DESCENDING = "descending"
    }
}
