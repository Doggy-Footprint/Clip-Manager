package com.doggy.clip_manager.core.data.operation

import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveNestingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepository()
    private val tar = TarFormatHandler(TarCompression.NONE)

    @Test
    fun readEntries_fiveHundredNestedHeadersOnASmallStack_reportsCorrupt() {
        val archive = HostileTarFixtures.tarGzWithLongNameHeadersInARow(tempFolder.newFile("nested.tar.gz"), count = 500)

        val outcome = onASmallStack { TarFormatHandler(TarCompression.GZIP).readEntries(archive, null) }

        assertEquals("${outcome.exceptionOrNull()}", ArchiveFailure.CORRUPT, outcome.failure)
    }

    @Test
    fun readEntries_everyKindOfHeaderBeforeOneEntryOnASmallStack_appliesThemAll() {
        val name = "folder/" + "n".repeat(200) + ".txt"
        val linkTarget = "t".repeat(180) + ".txt"
        val archive = HostileTarFixtures.tarWithEveryKindOfHeaderBeforeALink(tempFolder.newFile("link.tar"), name, linkTarget)

        val entry = onASmallStack { tar.readEntries(archive, null) }.getOrThrow().single()

        assertEquals(listOf(name, linkTarget, 1_546_300_800_000), listOf(entry.path, entry.symlinkTarget, entry.modifiedMillis))
    }

    @Test
    fun open_sparseFileInTwentyThousandPiecesOnASmallStack_readsEveryByte() {
        val archive = HostileTarFixtures.tarWithASparseFile(tempFolder.newFile("sparse.tar"), segments = 20_000)

        val content = onASmallStack {
            val entry = tar.readEntries(archive, null).single()
            tar.reader(archive, null).use { reader -> reader.open(entry).use { it.readBytes().toList() } }
        }

        assertEquals(List(40_000) { (it % 2).toByte() }, content.getOrThrow())
    }

    @Test
    fun readEntries_sparseFileThatIsCutOffOnASmallStack_reportsCorrupt() {
        val archive = HostileTarFixtures.tarWhoseSparseFileIsCutOff(tempFolder.newFile("cut.tar"), segments = 20_000)

        val outcome = onASmallStack { untrustedResult { tar.readEntries(archive, null) }.getOrThrow() }

        assertEquals("${outcome.exceptionOrNull()}", ArchiveFailure.CORRUPT, outcome.failure)
    }

    @Test
    fun listAndEdit_ofATarGzThatStartsWithTwoHundredThousandEmptyParts_work() = runTest {
        val archive = HostileTarFixtures.tarGzThatStartsWithEmptyParts(tempFolder.newFile("parts.tar.gz"), count = 200_000)

        repository.edit(archive, listOf(ArchiveEdit.Rename("a.txt", "b.txt"))).getOrThrow()

        assertEquals(listOf("b.txt"), repository.list(archive).entries.map { it.path })
    }

    @Test
    fun everyUse_ofA7zWithTwoHundredThousandEmptyBzip2Blocks_reportsCorrupt() = runTest {
        val archive = HostileSevenZFixtures.sevenZWithEmptyBzip2Blocks(tempFolder.newFile("blocks.7z"), count = 200_000)

        assertEquals(listOf("a.txt"), repository.list(archive).entries.map { it.path })
        assertEveryWayToUnpackIsRefused(archive)
    }

    private suspend fun assertEveryWayToUnpackIsRefused(archive: File) {
        val original = archive.readBytes()
        val extracted = tempFolder.newFolder("extracted")
        val copied = tempFolder.newFolder("copied")
        val attempts = mapOf(
            "open" to refusalOf { repository.open(archive, "a.txt") },
            "extract" to refusalOf { repository.extract(archive, "", extracted).getOrThrow() },
            "copy" to refusalOf { repository.unpack(archive, "a.txt", null, File(copied, "a.txt"), TransferMeter()) },
            "edit" to refusalOf { repository.edit(archive, listOf(ArchiveEdit.Rename("a.txt", "b.txt"))).getOrThrow() },
        )

        assertEquals(attempts.mapValues { ArchiveFailure.CORRUPT }, attempts)
        assertArrayEquals(original, archive.readBytes())
        assertEquals(emptyList<String>(), extracted.list().orEmpty().toList())
        assertEquals(setOf(archive.name, "extracted", "copied"), tempFolder.root.list().orEmpty().toSet())
    }

    private suspend fun refusalOf(attempt: suspend () -> Unit): ArchiveFailure? = try {
        attempt()
        null
    } catch (e: ArchiveException) {
        e.failure
    }

    private val Result<*>.failure: ArchiveFailure? get() = (exceptionOrNull() as? ArchiveException)?.failure

    private fun <T> onASmallStack(read: suspend () -> T): Result<T> {
        var outcome: Result<T>? = null
        Thread(null, { outcome = runCatching { runBlocking { read() } } }, "small stack", SMALL_STACK_BYTES).apply { start() }.join()
        return checkNotNull(outcome)
    }

    private companion object {
        const val SMALL_STACK_BYTES = 256L * 1024
    }
}
