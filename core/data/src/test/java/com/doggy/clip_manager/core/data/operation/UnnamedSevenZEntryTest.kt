package com.doggy.clip_manager.core.data.operation

import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UnnamedSevenZEntryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepository()

    private val operations by lazy { FileOperationRepository(ApplicationProvider.getApplicationContext(), repository) }

    private fun stdinArchive(name: String): File = File(tempFolder.newFolder(), name).also { target ->
        val fixture = javaClass.getResourceAsStream("/archives/unnamed-entry.7z") ?: error("missing fixture")
        fixture.use { input -> target.outputStream().use { input.copyTo(it) } }
    }

    private fun sevenZ(target: File, entries: List<Pair<String, String>>): File {
        SevenZOutputFile(target).use { out ->
            for ((name, text) in entries) {
                val bytes = text.toByteArray()
                out.putArchiveEntry(SevenZArchiveEntry().apply { this.name = name; size = bytes.size.toLong() })
                out.write(bytes)
                out.closeArchiveEntry()
            }
        }
        return target
    }

    @Test
    fun list_anEntryWithNoName_showsItUnderTheArchiveStemLike7Zip() = runTest {
        val listing = repository.list(stdinArchive("data.7z"))

        assertEquals(listOf(ArchiveEntry("data", isDirectory = false, size = 13)), listing.entries)
        assertNull(listing.failureReason)
    }

    @Test
    fun openAndExtract_anEntryWithNoName_readTheBytesUnderTheSameName() = runTest {
        val archive = stdinArchive("data.7z")
        val destination = tempFolder.newFolder("out")

        val bytes = repository.open(archive, "data")
        val extracted = repository.extract(archive, "data", destination).getOrThrow()

        assertEquals("hello unnamed", bytes.decodeToString())
        assertEquals(listOf(File(destination, "data")), extracted)
        assertEquals("hello unnamed", File(destination, "data").readText())
    }

    @Test
    fun list_severalEntriesWithNoName_numbersThemPastEveryTakenName() = runTest {
        val archive = sevenZ(File(tempFolder.newFolder(), "data.7z"), listOf("" to "one", "data" to "named", "" to "two"))

        val names = repository.list(archive).entries.map { it.path }

        assertEquals(listOf("data (2)", "data", "data (3)"), names)
        assertEquals("one", repository.open(archive, "data (2)").decodeToString())
        assertEquals("named", repository.open(archive, "data").decodeToString())
        assertEquals("two", repository.open(archive, "data (3)").decodeToString())
    }

    @Test
    fun extractBeside_anEntryWithNoName_landsInAFolderNamedAfterTheArchive() = runTest {
        val archive = stdinArchive("stdin.7z")

        val folder = operations.extract(archive, password = null).getOrThrow().folder

        assertEquals(File(archive.parentFile, "stdin"), folder)
        assertEquals("hello unnamed", File(folder, "stdin").readText())
    }

    @Test
    fun zip_ofAnEntryWithNoName_carriesItsBytesUnderTheSameName() = runTest {
        val archive = stdinArchive("stdin.7z")
        val target = File(tempFolder.newFolder("out"), "stdin.zip")

        operations.zip(listOf(FileOperationSource.Archived(archive, "stdin")), target).getOrThrow()

        val zipped = ZipFile(target).use { zip -> zip.entries().toList().associate { it.name to zip.getInputStream(it).readBytes().decodeToString() } }
        assertEquals(mapOf("stdin" to "hello unnamed"), zipped)
    }
}
