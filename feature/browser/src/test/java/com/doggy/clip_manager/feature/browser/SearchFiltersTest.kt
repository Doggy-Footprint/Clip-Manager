package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.model.FileEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

class SearchFiltersTest {
    private val now = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.MARCH, 10, 15, 30)
    }.timeInMillis

    private fun file(name: String, size: Long = 0L, modified: Long? = null) =
        FileEntry(File("/storage", name), isDirectory = false, isVideo = false, sizeBytes = size, modifiedMillis = modified)

    private val folder = FileEntry(File("/storage/Movies"), isDirectory = true, isVideo = false, sizeBytes = 2L shl 30, modifiedMillis = now)

    private fun SearchFilters.accepts(entry: FileEntry) = accepting(now)(entry)

    @Test
    fun eachEntryHasOneType() {
        val types = listOf("a.MP4", "a.jpg", "a.mp3", "a.cbz", "a.pdf", "a.txt", "a.hwp", "a.docx", "a.zip", "a.tar.gz", "a.7z", "a.apk", "noext")
            .associateWith { typeOf(file(it)) }

        assertEquals(
            mapOf(
                "a.MP4" to EntryType.VIDEO,
                "a.jpg" to EntryType.IMAGE,
                "a.mp3" to EntryType.AUDIO,
                "a.cbz" to EntryType.COMIC,
                "a.pdf" to EntryType.DOCUMENT,
                "a.txt" to EntryType.DOCUMENT,
                "a.hwp" to EntryType.DOCUMENT,
                "a.docx" to EntryType.DOCUMENT,
                "a.zip" to EntryType.ARCHIVE,
                "a.tar.gz" to EntryType.ARCHIVE,
                "a.7z" to EntryType.ARCHIVE,
                "a.apk" to null,
                "noext" to null,
            ),
            types,
        )
        assertEquals(EntryType.FOLDER, typeOf(folder))
    }

    @Test
    fun severalTypes_acceptAnyOfThem() {
        val filters = SearchFilters(types = setOf(EntryType.FOLDER, EntryType.IMAGE))

        assertTrue(filters.accepts(folder))
        assertTrue(filters.accepts(file("a.jpg")))
        assertFalse(filters.accepts(file("a.mp3")))
    }

    @Test
    fun today_startsAtMidnight() {
        val filters = SearchFilters(modified = ModifiedWithin.TODAY)
        val midnight = now - TimeUnit.MINUTES.toMillis(15 * 60 + 30)

        assertTrue(filters.accepts(file("a", modified = midnight)))
        assertFalse(filters.accepts(file("a", modified = midnight - 1)))
    }

    @Test
    fun theOtherDates_countBackFromNow() {
        val days = mapOf(ModifiedWithin.WEEK to 7L, ModifiedWithin.MONTH to 30L, ModifiedWithin.YEAR to 365L)

        days.forEach { (within, count) ->
            val edge = now - TimeUnit.DAYS.toMillis(count)
            assertTrue("$within", SearchFilters(modified = within).accepts(file("a", modified = edge)))
            assertFalse("$within", SearchFilters(modified = within).accepts(file("a", modified = edge - 1)))
        }
    }

    @Test
    fun aFileWithNoKnownDate_isLeftOutByADateFilter() {
        assertFalse(SearchFilters(modified = ModifiedWithin.YEAR).accepts(file("a")))
    }

    @Test
    fun size_isAMinimum() {
        val megabyte = 1_048_576L

        assertTrue(SearchFilters(minSize = MinSize.MB_10).accepts(file("a", size = 10 * megabyte)))
        assertFalse(SearchFilters(minSize = MinSize.MB_10).accepts(file("a", size = 10 * megabyte - 1)))
        assertFalse(SearchFilters(minSize = MinSize.MB_100).accepts(file("a", size = 99 * megabyte)))
        assertTrue(SearchFilters(minSize = MinSize.GB_1).accepts(file("a", size = 1024 * megabyte)))
    }

    @Test
    fun dateAndSizeFilters_hideFolders() {
        assertFalse(SearchFilters(modified = ModifiedWithin.TODAY).accepts(folder))
        assertFalse(SearchFilters(minSize = MinSize.MB_10).accepts(folder))
    }

    @Test
    fun differentFilters_mustAllMatch() {
        val filters = SearchFilters(types = setOf(EntryType.IMAGE), modified = ModifiedWithin.WEEK, minSize = MinSize.MB_10)

        assertTrue(filters.accepts(file("a.jpg", size = 1L shl 30, modified = now)))
        assertFalse(filters.accepts(file("a.mp3", size = 1L shl 30, modified = now)))
        assertFalse(filters.accepts(file("a.jpg", size = 1L, modified = now)))
        assertFalse(filters.accepts(file("a.jpg", size = 1L shl 30, modified = 0L)))
    }
}
