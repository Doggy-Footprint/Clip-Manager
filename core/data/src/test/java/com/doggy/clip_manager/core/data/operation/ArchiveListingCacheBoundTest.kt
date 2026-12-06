package com.doggy.clip_manager.core.data.operation

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveListingCacheBoundTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class CountingHandler(private val entryCount: Int) : ArchiveFormatHandler {
        var reads = 0

        override suspend fun readEntries(archive: File, password: CharArray?): List<RawArchiveEntry> {
            reads++
            return List(entryCount) { RawArchiveEntry("f$it", isDirectory = false, size = 0) }
        }

        override fun isEncrypted(archive: File) = false

        override fun reader(archive: File, password: CharArray?): ArchiveEntryReader = error("not read")

        override suspend fun write(target: File, entries: List<WritableArchiveEntry>) = error("not written")
    }

    private fun archiveOf(entryCount: Int) = tempFolder.newFile() to CountingHandler(entryCount)

    @Test
    fun read_ofTwoArchivesOverTheBoundTogether_dropsTheLeastRecentlyUsed() = runTest {
        val (first, firstHandler) = archiveOf(ArchiveListingCache.ENTRIES_KEPT * 3 / 5)
        val (second, secondHandler) = archiveOf(ArchiveListingCache.ENTRIES_KEPT * 3 / 5)

        ArchiveListingCache.read(first, firstHandler)
        ArchiveListingCache.read(second, secondHandler)
        ArchiveListingCache.read(first, firstHandler)

        assertEquals(2, firstHandler.reads)
    }

    @Test
    fun read_ofAnArchiveOverTheBoundAlone_isNeverKept() = runTest {
        val (huge, handler) = archiveOf(ArchiveListingCache.ENTRIES_KEPT + 1)

        ArchiveListingCache.read(huge, handler)
        ArchiveListingCache.read(huge, handler)

        assertEquals(2, handler.reads)
    }

    @Test
    fun read_overTheBound_keepsTheArchiveUsedMostRecently() = runTest {
        val (first, firstHandler) = archiveOf(ArchiveListingCache.ENTRIES_KEPT * 2 / 5)
        val (second, secondHandler) = archiveOf(ArchiveListingCache.ENTRIES_KEPT * 2 / 5)
        val (third, thirdHandler) = archiveOf(ArchiveListingCache.ENTRIES_KEPT * 2 / 5)

        ArchiveListingCache.read(first, firstHandler)
        ArchiveListingCache.read(second, secondHandler)
        ArchiveListingCache.read(first, firstHandler)
        ArchiveListingCache.read(third, thirdHandler)
        ArchiveListingCache.read(first, firstHandler)
        ArchiveListingCache.read(second, secondHandler)

        assertEquals(listOf(1, 2), listOf(firstHandler.reads, secondHandler.reads))
    }
}
