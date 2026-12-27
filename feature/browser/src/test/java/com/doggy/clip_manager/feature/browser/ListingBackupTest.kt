package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ListingBackupTest {
    private val options = ListingOptions(sort = SortKey.SIZE, descending = true, showHidden = true)

    @Test
    fun import_ofAnExport_bringsBackHowTheListWasShown() = runBlocking {
        val exported = ListingBackup(InMemoryListingOptionsStore(options, EntryLayout.GRID)).export()
        val fresh = InMemoryListingOptionsStore()

        ListingBackup(fresh).import(exported)

        assertEquals(options, fresh.stored)
        assertEquals(EntryLayout.GRID, fresh.layout)
    }

    @Test
    fun import_fromAnotherVersion_usesTheDefaultForWhatItDoesNotKnow() = runBlocking {
        val store = InMemoryListingOptionsStore(options, EntryLayout.GRID)

        ListingBackup(store).import("""{"sort":"COLOR","descending":true,"added":1}""")

        assertEquals(ListingOptions(descending = true), store.stored)
        assertEquals(EntryLayout.LIST, store.layout)
    }

    @Test
    fun import_ofSomethingElse_failsAndChangesNothing() {
        val store = InMemoryListingOptionsStore(options, EntryLayout.GRID)

        assertThrows(SerializationException::class.java) { runBlocking { ListingBackup(store).import("not json") } }

        assertEquals(options, store.stored)
        assertEquals(EntryLayout.GRID, store.layout)
    }
}
