package com.doggy.clip_manager.feature.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ListingOptionsStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun load_withNothingSaved_returnsDefaults() {
        assertEquals(ListingOptions(), SharedPreferencesListingOptionsStore(context).load())
    }

    @Test
    fun save_thenLoadFromANewStore_returnsSavedOptions() {
        val saved = ListingOptions(sort = SortKey.SIZE, descending = true, showHidden = true)

        SharedPreferencesListingOptionsStore(context).save(saved)

        assertEquals(saved, SharedPreferencesListingOptionsStore(context).load())
    }

    @Test
    fun layout_X15_defaultsToTheListAndKeepsTheSavedChoice() {
        assertEquals(EntryLayout.LIST, SharedPreferencesListingOptionsStore(context).loadLayout())

        SharedPreferencesListingOptionsStore(context).saveLayout(EntryLayout.GRID)

        assertEquals(EntryLayout.GRID, SharedPreferencesListingOptionsStore(context).loadLayout())
        assertEquals(ListingOptions(), SharedPreferencesListingOptionsStore(context).load())
    }
}
