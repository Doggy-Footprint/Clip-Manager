package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.util.Date
import java.util.zip.CRC32
import kotlinx.coroutines.test.runTest
import net.lingala.zip4j.ZipFile
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile as ZipArchiveReader
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveRepositoryEditTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepository()

    private val origBytes = "orig-content".toByteArray()
    private val nestedBytes = "nested-content".toByteArray()
    private val pastedBytes = "pasted-content".toByteArray()

    private fun initialEntries() = mapOf("orig.txt" to origBytes, "dir/nested.txt" to nestedBytes)

    @Test
    fun edit_zip_appliesEveryEditKindAndKeepsTheFormat() = runTest {
        runFullScenario(ArchiveFixtures.buildZip(tempFolder.newFile("edit.zip"), initialEntries()), "zip")
    }

    @Test
    fun edit_cbz_appliesEveryEditKindAndKeepsTheFormat() = runTest {
        runFullScenario(ArchiveFixtures.buildZip(tempFolder.newFile("edit.cbz"), initialEntries()), "zip")
    }

    @Test
    fun edit_sevenZ_appliesEveryEditKindAndKeepsTheFormat() = runTest {
        runFullScenario(ArchiveFixtures.build7z(tempFolder.newFile("edit.7z"), initialEntries()), "7z")
    }

    @Test
    fun edit_tarXz_appliesEveryEditKindAndKeepsTheFormat() = runTest {
        runFullScenario(ArchiveFixtures.buildTarXz(tempFolder.newFile("edit.tar.xz"), initialEntries()), "xz")
    }

    @Test
    fun edit_tarGz_appliesEveryEditKindAndKeepsTheFormat() = runTest {
        runFullScenario(ArchiveFixtures.buildTarGz(tempFolder.newFile("edit.tar.gz"), initialEntries()), "gzip")
    }

    @Test
    fun edit_tar_appliesEveryEditKindAndKeepsTheFormat() = runTest {
        runFullScenario(ArchiveFixtures.buildTar(tempFolder.newFile("edit.tar"), initialEntries()), "tar")
    }

    private suspend fun runFullScenario(archive: File, expectedMagic: String) {
        var result = repository.edit(archive, listOf(ArchiveEdit.Rename("orig.txt", "renamed.txt")))
        assertTrue("rename failed: ${result.exceptionOrNull()}", result.isSuccess)
        var listing = repository.list(archive)
        assertFalse(listing.entries.any { it.path == "orig.txt" })
        assertTrue(listing.entries.any { it.path == "renamed.txt" })
        assertArrayEquals(origBytes, repository.open(archive, "renamed.txt"))

        result = repository.edit(archive, listOf(ArchiveEdit.Copy("renamed.txt", "copy.txt")))
        assertTrue("copy failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(origBytes, repository.open(archive, "copy.txt"))
        assertArrayEquals(origBytes, repository.open(archive, "renamed.txt"))

        assertTrue(
            "setup sanity: dir/nested.txt must exist under dir/ before the move",
            repository.list(archive, "dir").entries.any { it.path == "dir/nested.txt" },
        )
        result = repository.edit(archive, listOf(ArchiveEdit.Move("dir/nested.txt", "moved.txt")))
        assertTrue("move failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertFalse(
            "dir/nested.txt must be gone from dir/ after the move",
            repository.list(archive, "dir").entries.any { it.path == "dir/nested.txt" },
        )
        assertArrayEquals(nestedBytes, repository.open(archive, "moved.txt"))

        result = repository.edit(archive, listOf(ArchiveEdit.Delete("copy.txt")))
        assertTrue("delete failed: ${result.exceptionOrNull()}", result.isSuccess)
        listing = repository.list(archive)
        assertFalse(listing.entries.any { it.path == "copy.txt" })

        val pasted = tempFolder.newFile("pasted-${archive.name}.txt").apply { writeBytes(pastedBytes) }
        result = repository.edit(archive, listOf(ArchiveEdit.Paste("", "pasted.txt", pasted)))
        assertTrue("paste failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(pastedBytes, repository.open(archive, "pasted.txt"))

        result = repository.edit(archive, listOf(ArchiveEdit.CreateZip(listOf("renamed.txt", "moved.txt"), "bundle.zip")))
        assertTrue("createZip failed: ${result.exceptionOrNull()}", result.isSuccess)
        val bundleBytes = repository.open(archive, "bundle.zip")
        val bundleFile = tempFolder.newFile("bundle-${archive.name}.zip")
        bundleFile.writeBytes(bundleBytes)
        val bundleZip = ZipFile(bundleFile)
        val bundleNames = bundleZip.fileHeaders.map { it.fileName }.toSet()
        assertEquals(setOf("renamed.txt", "moved.txt"), bundleNames)
        assertArrayEquals(origBytes, bundleZip.getInputStream(bundleZip.getFileHeader("renamed.txt")).readBytes())
        assertArrayEquals(nestedBytes, bundleZip.getInputStream(bundleZip.getFileHeader("moved.txt")).readBytes())

        assertEquals("archive container format must be unchanged after edits", expectedMagic, detectMagic(archive))
    }

    @Test
    fun editAndList_folderA_leaveTheSiblingFolderWhoseNameStartsWithA() = runTest {
        val archive = ArchiveFixtures.buildZip(
            tempFolder.newFile("siblings.zip"),
            mapOf("a/x.txt" to origBytes, "ab/y.txt" to nestedBytes),
        )

        val crc = CRC32().apply { update(origBytes) }.value
        assertEquals(listOf(ArchiveEntry("a/x.txt", false, origBytes.size.toLong(), crc)), repository.list(archive, "a").entries)

        val result = repository.edit(archive, listOf(ArchiveEdit.Delete("a")))

        assertTrue("delete failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(listOf("ab"), repository.list(archive).entries.map { it.path })
        assertArrayEquals(nestedBytes, repository.open(archive, "ab/y.txt"))
    }

    @Test
    fun edit_tar_writesAnEmptyFolderBackAsAFolder() = runTest {
        val archive = ArchiveFixtures.buildTar(tempFolder.newFile("folders.tar"), mapOf("empty/" to ByteArray(0), "keep.txt" to origBytes))
        assertTrue("setup: empty must start as a folder", repository.list(archive).entries.single { it.path == "empty" }.isDirectory)

        val result = repository.edit(archive, listOf(ArchiveEdit.Rename("keep.txt", "kept.txt")))

        assertTrue("rename failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(
            listOf(ArchiveEntry("empty", true, 0), ArchiveEntry("kept.txt", false, origBytes.size.toLong())),
            repository.list(archive).entries.sortedBy { it.path },
        )
        val extracted = tempFolder.newFolder("folders-out")
        repository.extract(archive, "", extracted).getOrThrow()
        assertTrue(File(extracted, "empty").isDirectory)
    }

    @Test
    fun edit_failingBeforeTheReplace_keepsOriginalBytesAndLeavesNoTempFiles() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("replace-fail.zip"), initialEntries())
        val originalBytes = archive.readBytes()
        val parentBefore = archive.parentFile!!.listFiles()!!.map { it.name }.toSet()

        val repositoryWithFailingReplace = object : ArchiveRepository() {
            public override fun beforeReplace(completed: File, original: File) {
                throw IllegalStateException("injected replace failure")
            }
        }

        val result = repositoryWithFailingReplace.edit(archive, listOf(ArchiveEdit.Delete("orig.txt")))

        assertTrue(result.isFailure)
        assertArrayEquals(originalBytes, archive.readBytes())
        val parentAfter = archive.parentFile!!.listFiles()!!.map { it.name }.toSet()
        assertEquals("no temp files should remain in the archive's directory", parentBefore, parentAfter)
    }

    private fun detectMagic(file: File): String {
        val head = file.inputStream().use { it.readNBytes(6) }
        return when {
            head.size >= 6 && head[0] == 0x37.toByte() && head[1] == 0x7A.toByte() &&
                head[2] == 0xBC.toByte() && head[3] == 0xAF.toByte() -> "7z"
            head.size >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() -> "zip"
            head.size >= 2 && head[0] == 0x1F.toByte() && head[1] == 0x8B.toByte() -> "gzip"
            head.size >= 6 && head[0] == 0xFD.toByte() && head[1] == 0x37.toByte() &&
                head[2] == 0x7A.toByte() && head[3] == 0x58.toByte() && head[4] == 0x5A.toByte() -> "xz"
            else -> "tar"
        }
    }

    @Test
    fun edit_tarThatHoldsTwoVersionsOfAFile_keepsTheLatest() = runTest {
        val archive = tempFolder.newFile("versions.tar").also { file ->
            TarArchiveOutputStream(file.outputStream()).use { tar ->
                listOf("notes.txt" to "old", "drop.txt" to "drop", "notes.txt" to "the newer text").forEach { (path, text) ->
                    tar.putArchiveEntry(TarArchiveEntry(path).apply { size = text.length.toLong() })
                    tar.write(text.toByteArray())
                    tar.closeArchiveEntry()
                }
            }
        }
        val latest = ArchiveEntry("notes.txt", false, "the newer text".length.toLong())
        assertTrue(latest in repository.list(archive).entries)
        assertEquals("the newer text", repository.open(archive, "notes.txt").decodeToString())

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        assertEquals(listOf(latest), repository.list(archive).entries)
        assertEquals("the newer text", repository.open(archive, "notes.txt").decodeToString())
    }

    @Test
    fun edit_tar_keepsTheModeOwnerAndTimeOfTheOtherEntries() = runTest {
        val archive = tempFolder.newFile("project.tar").also { file ->
            TarArchiveOutputStream(file.outputStream()).use { tar ->
                listOf("bin/", "bin/run.sh", "drop.txt").forEach { path ->
                    val entry = TarArchiveEntry(path).apply {
                        mode = "0750".toInt(radix = 8)
                        setIds(1000, 1001)
                        setNames("me", "us")
                        modTime = Date(NEW_YEAR_2020)
                    }
                    tar.putArchiveEntry(entry)
                    tar.closeArchiveEntry()
                }
            }
        }
        val before = tarHeadersOf(archive)

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        assertEquals(before - "drop.txt", tarHeadersOf(archive))
    }

    private fun tarHeadersOf(archive: File): Map<String, List<Any>> = TarArchiveInputStream(archive.inputStream()).use { tar ->
        generateSequence { tar.nextEntry }.associate { it.name to listOf(it.mode, it.longUserId, it.longGroupId, it.userName, it.groupName, it.modTime) }
    }

    private companion object {
        const val NEW_YEAR_2020 = 1_577_836_800_000L
        const val WINDOWS_READ_ONLY = 1L
    }

    @Test
    fun edit_zip_keepsTheModesAndLinksOfTheOtherEntries() = runTest {
        val modes = mapOf("bin/" to "40750", "bin/run.sh" to "100755", "current" to "120777", "drop.txt" to "100644").mapValues { (_, mode) -> mode.toInt(radix = 8) }
        val archive = tempFolder.newFile("project.zip").also { file ->
            ZipArchiveOutputStream(file).use { zip ->
                modes.forEach { (path, mode) ->
                    zip.putArchiveEntry(ZipArchiveEntry(path).apply { unixMode = mode })
                    if (path == "current") zip.write("bin/run.sh".toByteArray())
                    zip.closeArchiveEntry()
                }
            }
        }

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        val kept = ZipArchiveReader.builder().setFile(archive).get().use { zip -> zip.entries.asSequence().associate { it.name to it.unixMode } }
        assertEquals(modes - "drop.txt", kept)
        assertEquals("bin/run.sh", repository.open(archive, "current").decodeToString())
    }

    @Test
    fun edit_zip_keepsTheReadOnlyFlagThatWindowsSet() = runTest {
        val archive = tempFolder.newFile("windows.zip").also { file ->
            ZipArchiveOutputStream(file).use { zip ->
                listOf("locked.txt", "drop.txt").forEach { path ->
                    zip.putArchiveEntry(ZipArchiveEntry(path).apply { externalAttributes = WINDOWS_READ_ONLY })
                    zip.closeArchiveEntry()
                }
            }
        }

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        val kept = ZipArchiveReader.builder().setFile(archive).get().use { zip -> zip.entries.asSequence().single() }
        assertEquals("locked.txt" to WINDOWS_READ_ONLY, kept.name to kept.externalAttributes)
    }

    @Test
    fun edit_sevenZ_keepsTheAttributesAndTimesOfTheOtherEntries() = runTest {
        val archive = tempFolder.newFile("project.7z").also { file ->
            SevenZOutputFile(file).use { sevenZ ->
                listOf("locked.txt", "folder", "drop.txt").forEach { path ->
                    val entry = SevenZArchiveEntry().apply {
                        name = path
                        isDirectory = path == "folder"
                        creationDate = Date(NEW_YEAR_2020)
                        lastModifiedDate = Date(NEW_YEAR_2020 + 1_000)
                        accessDate = Date(NEW_YEAR_2020 + 2_000)
                        hasWindowsAttributes = true
                        windowsAttributes = WINDOWS_READ_ONLY.toInt()
                    }
                    sevenZ.putArchiveEntry(entry)
                    if (path != "folder") sevenZ.write(path.toByteArray())
                    sevenZ.closeArchiveEntry()
                }
            }
        }

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        val facts = listOf(NEW_YEAR_2020, NEW_YEAR_2020 + 1_000, NEW_YEAR_2020 + 2_000, true, WINDOWS_READ_ONLY.toInt())
        assertEquals(mapOf("locked.txt" to facts, "folder" to facts), sevenZFactsOf(archive))
    }

    private fun sevenZFactsOf(archive: File): Map<String, List<Any>> = SevenZFile.builder().setFile(archive).get().use { sevenZ ->
        sevenZ.entries.associate { it.name to listOf(it.creationDate.time, it.lastModifiedDate.time, it.accessDate.time, it.hasWindowsAttributes, it.windowsAttributes) }
    }
}
