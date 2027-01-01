package com.doggy.clip_manager.core.data.operation

import java.io.File
import kotlinx.coroutines.test.runTest
import net.lingala.zip4j.ZipFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveLinksTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepository()

    private fun tar(write: TarArchiveOutputStream.() -> Unit): File = tempFolder.newFile("links.tar").also { file ->
        TarArchiveOutputStream(file.outputStream()).use { it.write() }
    }

    private fun TarArchiveOutputStream.file(path: String, text: String) {
        putArchiveEntry(TarArchiveEntry(path).apply { size = text.length.toLong() })
        write(text.toByteArray())
        closeArchiveEntry()
    }

    private fun TarArchiveOutputStream.link(path: String, target: String, type: Byte) {
        putArchiveEntry(TarArchiveEntry(path, type).apply { linkName = target })
        closeArchiveEntry()
    }

    private fun TarArchiveOutputStream.hardLink(path: String, target: String) = link(path, target, TarConstants.LF_LINK)

    private fun TarArchiveOutputStream.symbolicLink(path: String, target: String) = link(path, target, TarConstants.LF_SYMLINK)

    private suspend fun extracted(archive: File): Map<String, String> {
        val destination = tempFolder.newFolder()
        repository.extract(archive, "", destination).getOrThrow()
        return destination.walkTopDown().filter { it.isFile }.associate { it.relativeTo(destination).invariantSeparatorsPath to it.readText() }
    }

    private fun stored(archive: File): Map<String, String> = TarArchiveInputStream(archive.inputStream()).use { tar ->
        generateSequence { tar.nextEntry }.associate { entry ->
            entry.name to when {
                entry.isSymbolicLink -> "symbolic link to ${entry.linkName}"
                entry.isLink -> "hard link to ${entry.linkName}"
                else -> tar.readBytes().decodeToString()
            }
        }
    }

    @Test
    fun hardLink_isListedOpenedAndExtractedWithTheContentOfItsFile() = runTest {
        val archive = tar {
            file("a.txt", "content")
            hardLink("sub/b.txt", "a.txt")
        }

        assertEquals(listOf(ArchiveEntry("sub/b.txt", false, 7)), repository.list(archive, "sub").entries)
        assertEquals("content", repository.open(archive, "sub/b.txt").decodeToString())
        assertEquals(mapOf("a.txt" to "content", "sub/b.txt" to "content"), extracted(archive))
    }

    @Test
    fun folderWithAHardLinkToAFileOutsideIt_isExtractedOnItsOwnWithTheContent() = runTest {
        val archive = tar {
            file("a.txt", "content")
            hardLink("sub/b.txt", "a.txt")
        }
        val destination = tempFolder.newFolder()

        repository.extract(archive, "sub", destination).getOrThrow()

        assertEquals("content", File(destination, "sub/b.txt").readText())
    }

    @Test
    fun hardLink_toAVersionThatIsReplacedLater_keepsTheContentItPointedAt() = runTest {
        val archive = tar {
            file("a.txt", "old")
            hardLink("b.txt", "a.txt")
            file("drop.txt", "drop")
            file("a.txt", "newer")
        }
        val expected = mapOf("b.txt" to "old", "a.txt" to "newer")

        assertEquals(expected + ("drop.txt" to "drop"), extracted(archive))

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        assertEquals(expected, extracted(archive))
    }

    @Test
    fun hardLink_whoseFileIsMissing_failsTheExtractionWithTheReason() = runTest {
        val archive = tar { hardLink("b.txt", "a.txt") }
        val destination = tempFolder.newFolder()

        val result = repository.extract(archive, "", destination)

        assertEquals("원본 파일이 빠진 링크가 들어 있습니다", result.exceptionOrNull()?.message)
        assertTrue(destination.list().orEmpty().isEmpty())
    }

    @Test
    fun symbolicLinkToAFileInTheArchive_isExtractedWithItsContent() = runTest {
        val archive = tar {
            symbolicLink("bin/tool", "latest")
            symbolicLink("bin/latest", "../lib/tool-2")
            file("lib/tool-2", "content")
        }

        assertEquals("content", repository.open(archive, "bin/tool").decodeToString())
        assertEquals(mapOf("bin/tool" to "content", "bin/latest" to "content", "lib/tool-2" to "content"), extracted(archive))
    }

    @Test
    fun editingBesideLinks_keepsEveryLink() = runTest {
        val archive = tar {
            file("a.txt", "content")
            file("drop.txt", "drop")
            hardLink("b.txt", "a.txt")
            symbolicLink("current", "a.txt")
            symbolicLink("outside", "../elsewhere")
            hardLink("orphan.txt", "missing.txt")
        }

        repository.edit(archive, listOf(ArchiveEdit.Delete("drop.txt"))).getOrThrow()

        val expected = mapOf(
            "a.txt" to "content",
            "b.txt" to "hard link to a.txt",
            "current" to "symbolic link to a.txt",
            "outside" to "symbolic link to ../elsewhere",
            "orphan.txt" to "hard link to missing.txt",
        )
        assertEquals(expected, stored(archive))
    }

    @Test
    fun deletingTheFileThatHardLinksShare_keepsItsContentUnderTheOtherNames() = runTest {
        val archive = tar {
            file("a.txt", "content")
            hardLink("b.txt", "a.txt")
            hardLink("c.txt", "a.txt")
        }

        repository.edit(archive, listOf(ArchiveEdit.Delete("a.txt"))).getOrThrow()

        assertEquals(mapOf("b.txt" to "content", "c.txt" to "hard link to b.txt"), stored(archive))
    }

    @Test
    fun renamingTheFileAHardLinkShares_keepsTheLinkOnTheNewName() = runTest {
        val archive = tar {
            file("dir/a.txt", "content")
            hardLink("b.txt", "dir/a.txt")
        }

        repository.edit(archive, listOf(ArchiveEdit.Rename("dir", "renamed"))).getOrThrow()

        assertEquals(mapOf("renamed/a.txt" to "content", "b.txt" to "hard link to renamed/a.txt"), stored(archive))
    }

    @Test
    fun copyingAFolderWithLinks_keepsTheContentOfBoth() = runTest {
        val archive = tar {
            file("dir/a.txt", "content")
            hardLink("dir/b.txt", "dir/a.txt")
        }

        repository.edit(archive, listOf(ArchiveEdit.Copy("dir", "copied"))).getOrThrow()

        assertEquals(listOf("dir/a.txt", "dir/b.txt", "copied/a.txt", "copied/b.txt").associateWith { "content" }, extracted(archive))
    }

    @Test
    fun deletingAFolderThatTenThousandHardLinksShare_keepsEveryContentWithinAMinute() = runTest {
        val names = List(10_000) { "$it.txt" }
        val archive = tar {
            names.forEach { file("first/$it", it) }
            names.forEach {
                hardLink("second/$it", "first/$it")
                file("other/$it", "other")
            }
        }

        repository.edit(archive, listOf(ArchiveEdit.Delete("first"))).getOrThrow()

        assertEquals(names.associateBy { "second/$it" } + names.associate { "other/$it" to "other" }, stored(archive))
    }

    @Test
    fun zippingAHardLinkInsideTheTar_storesTheContent() = runTest {
        val archive = tar {
            file("a.txt", "content")
            hardLink("b.txt", "a.txt")
        }

        repository.edit(archive, listOf(ArchiveEdit.CreateZip(listOf("b.txt"), "bundle.zip"))).getOrThrow()

        val bundle = tempFolder.newFile("bundle.zip").apply { writeBytes(repository.open(archive, "bundle.zip")) }
        val zip = ZipFile(bundle)
        assertEquals("content", zip.getInputStream(zip.getFileHeader("b.txt")).readBytes().decodeToString())
    }
}
