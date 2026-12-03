package com.doggy.clip_manager.core.data

import com.doggy.clip_manager.core.model.ChildCount
import com.doggy.clip_manager.core.model.FileEntry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class FileArrangementTest {

    private val root = File("/storage/emulated/0")

    private fun folder(name: String, modified: Long = 0L, visible: Int = 0, hidden: Int = 0) =
        FileEntry(File(root, name), isDirectory = true, isVideo = false, modifiedMillis = modified, children = ChildCount(visible, hidden))

    private fun file(name: String, size: Long = 0L, modified: Long = 0L) =
        FileEntry(File(root, name), isDirectory = false, isVideo = false, sizeBytes = size, modifiedMillis = modified)

    private fun names(entries: List<FileEntry>, sort: SortKey, descending: Boolean = false): List<String> =
        FileListing.arrange(entries, ListingOptions(sort, descending)).map { it.file.name }

    @Test
    fun name_ascending_isNaturalCaseInsensitiveWithFoldersFirst() {
        val entries = listOf(file("item_10.txt"), file("Item_2.txt"), file("b.txt"), folder("zeta"), folder("Alpha"), file("item_1.txt"))

        assertEquals(
            listOf("Alpha", "zeta", "b.txt", "item_1.txt", "Item_2.txt", "item_10.txt"),
            names(entries, SortKey.NAME),
        )
    }

    @Test
    fun name_descending_reversesEachGroupAndKeepsFoldersFirst() {
        val entries = listOf(file("item_10.txt"), file("Item_2.txt"), folder("zeta"), folder("Alpha"))

        assertEquals(listOf("zeta", "Alpha", "item_10.txt", "Item_2.txt"), names(entries, SortKey.NAME, descending = true))
    }

    @Test
    fun name_comparesLongDigitRunsByValue() {
        val entries = listOf(file("ep_100000000000000000001.mp4"), file("ep_99999999999999999999.mp4"), file("ep_007.mp4"))

        assertEquals(
            listOf("ep_007.mp4", "ep_99999999999999999999.mp4", "ep_100000000000000000001.mp4"),
            names(entries, SortKey.NAME),
        )
    }

    @Test
    fun date_ordersByModifiedTimeInBothDirectionsWithFoldersFirst() {
        val entries = listOf(file("new.txt", modified = 300), file("old.txt", modified = 100), folder("recent", modified = 500), folder("early", modified = 50))

        assertEquals(listOf("early", "recent", "old.txt", "new.txt"), names(entries, SortKey.DATE))
        assertEquals(listOf("recent", "early", "new.txt", "old.txt"), names(entries, SortKey.DATE, descending = true))
    }

    @Test
    fun size_ordersFilesByBytesAndFoldersByItemCount() {
        val entries = listOf(file("big.bin", size = 9_000), file("small.bin", size = 10), folder("many", visible = 40), folder("few", visible = 2))

        assertEquals(listOf("few", "many", "small.bin", "big.bin"), names(entries, SortKey.SIZE))
        assertEquals(listOf("many", "few", "big.bin", "small.bin"), names(entries, SortKey.SIZE, descending = true))
    }

    @Test
    fun type_ordersByExtensionThenNameWithFoldersByName() {
        val entries = listOf(file("b.mp4"), file("a.TXT"), file("c.jpg"), file("a.mp4"), folder("y"), folder("x"))

        assertEquals(listOf("x", "y", "c.jpg", "a.mp4", "b.mp4", "a.TXT"), names(entries, SortKey.TYPE))
        assertEquals(listOf("x", "y", "a.TXT", "a.mp4", "b.mp4", "c.jpg"), names(entries, SortKey.TYPE, descending = true))
    }

    @Test
    fun size_countsHiddenChildrenOnlyWhenTheyAreShown() {
        val entries = listOf(folder("dotfiles", visible = 1, hidden = 9), folder("photos", visible = 5))

        assertEquals(listOf("dotfiles", "photos"), FileListing.arrange(entries, ListingOptions(SortKey.SIZE)).map { it.file.name })
        assertEquals(
            listOf("photos", "dotfiles"),
            FileListing.arrange(entries, ListingOptions(SortKey.SIZE, showHidden = true)).map { it.file.name },
        )
    }

    @Test
    fun hidden_entriesAreDroppedByDefaultAndSortedInWhenShown() {
        val entries = listOf(file(".profile"), file("b.txt"), folder(".config"), folder("music"))

        assertEquals(listOf("music", "b.txt"), FileListing.arrange(entries, ListingOptions()).map { it.file.name })
        assertEquals(
            listOf(".config", "music", ".profile", "b.txt"),
            FileListing.arrange(entries, ListingOptions(showHidden = true)).map { it.file.name },
        )
    }

    @Test
    fun ties_fallBackToNameAscending() {
        val entries = listOf(file("b.bin", size = 5), file("a.bin", size = 5), file("c.bin", size = 5))

        assertEquals(listOf("a.bin", "b.bin", "c.bin"), names(entries, SortKey.SIZE, descending = true))
    }
}
