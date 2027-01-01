package com.doggy.clip_manager.core.data.operation

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveRepositoryFormatsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepository()

    private val fixtureEntries = mapOf(
        "a.txt" to "hello-a".toByteArray(),
        "dir/b.txt" to "hello-b-in-dir".toByteArray(),
    )

    @Test
    fun listAndExtract_zip_namesAndBytesMatchFixture() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("case.zip"), fixtureEntries)
        assertListingAndExtraction(archive)
    }

    @Test
    fun listAndExtract_cbz_namesAndBytesMatchFixture() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("case.cbz"), fixtureEntries)
        assertListingAndExtraction(archive)
    }

    @Test
    fun listAndExtract_sevenZ_namesAndBytesMatchFixture() = runTest {
        val archive = ArchiveFixtures.build7z(tempFolder.newFile("case.7z"), fixtureEntries)
        assertListingAndExtraction(archive)
    }

    @Test
    fun listAndExtract_tarXz_namesAndBytesMatchFixture() = runTest {
        val archive = ArchiveFixtures.buildTarXz(tempFolder.newFile("case.tar.xz"), fixtureEntries)
        assertListingAndExtraction(archive)
    }

    @Test
    fun listAndExtract_tarGz_namesAndBytesMatchFixture() = runTest {
        val archive = ArchiveFixtures.buildTarGz(tempFolder.newFile("case.tar.gz"), fixtureEntries)
        assertListingAndExtraction(archive)
    }

    @Test
    fun listAndExtract_tar_namesAndBytesMatchFixture() = runTest {
        val archive = ArchiveFixtures.buildTar(tempFolder.newFile("case.tar"), fixtureEntries)
        assertListingAndExtraction(archive)
    }

    private suspend fun assertListingAndExtraction(archive: File) {
        val rootListing = repository.list(archive)
        assertEquals(null, rootListing.failureReason)
        assertEquals(setOf("a.txt", "dir"), rootListing.entries.map { it.path }.toSet())
        assertEquals(false, rootListing.entries.single { it.path == "a.txt" }.isDirectory)
        assertEquals(true, rootListing.entries.single { it.path == "dir" }.isDirectory)

        val dirListing = repository.list(archive, "dir")
        assertEquals(null, dirListing.failureReason)
        assertEquals(setOf("dir/b.txt"), dirListing.entries.map { it.path }.toSet())
        assertEquals(false, dirListing.entries.single().isDirectory)

        val destination = tempFolder.newFolder("extract-${archive.name}")
        val result = repository.extract(archive, "", destination)
        assertTrue("extract should succeed for ${archive.name}: ${result.exceptionOrNull()}", result.isSuccess)

        fixtureEntries.forEach { (path, bytes) ->
            val extracted = File(destination, path)
            assertTrue("expected $path to be extracted under ${destination}", extracted.exists())
            assertEquals(bytes.toList(), extracted.readBytes().toList())
        }
    }

    @Test
    fun list_tarWhoseCompressedStreamIsInTwoParts_showsTheEntriesOfBoth() = runTest {
        val tar = ArchiveFixtures.buildTarBytes(linkedMapOf("a.txt" to "hello-a".toByteArray(), "b.txt" to "hello-b".toByteArray()))
        val parts = listOf(tar.copyOfRange(0, BYTES_OF_THE_FIRST_ENTRY), tar.copyOfRange(BYTES_OF_THE_FIRST_ENTRY, tar.size))
        val gzip = tempFolder.newFile("parts.tar.gz").apply { outputStream().use { out -> parts.forEach { part -> out.write(compressed(part, ::GZIPOutputStream)) } } }
        val xz = tempFolder.newFile("parts.tar.xz").apply { outputStream().use { out -> parts.forEach { part -> out.write(compressed(part) { XZOutputStream(it, LZMA2Options()) }) } } }

        val listed = listOf(gzip, xz).map { archive -> repository.list(archive).entries.map { it.path } }

        assertEquals(listOf(listOf("a.txt", "b.txt"), listOf("a.txt", "b.txt")), listed)
    }

    private fun compressed(bytes: ByteArray, compressor: (OutputStream) -> OutputStream): ByteArray =
        ByteArrayOutputStream().also { out -> compressor(out).use { it.write(bytes) } }.toByteArray()

    private companion object {
        const val BYTES_OF_THE_FIRST_ENTRY = 1024
    }
}
