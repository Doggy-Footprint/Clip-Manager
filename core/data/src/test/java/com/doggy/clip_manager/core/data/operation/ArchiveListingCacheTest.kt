package com.doggy.clip_manager.core.data.operation

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveListingCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val archives = ArchiveRepository()

    private fun album(target: File = File(tempFolder.newFolder(), "album.tar.gz")): File =
        ArchiveFixtures.buildTarGz(target, mapOf("big.bin" to payload(64), "sub/a.txt" to payload(3)))

    @Test
    fun list_ofAFolderInAnArchiveAlreadyListed_doesNotReadTheArchiveAgain() = runTest {
        val archive = album()
        archives.list(archive)
        archive.setReadable(false)

        val inside = try {
            archives.list(archive, "sub")
        } finally {
            archive.setReadable(true)
        }

        assertEquals(listOf("sub/a.txt"), inside.entries.map { it.path })
    }

    private fun lockedAlbum(): File =
        ArchiveFixtures.buildZip(File(tempFolder.newFolder(), "locked.zip"), mapOf("big.bin" to payload(64), "sub/a.png" to payload(3)), "secret".toCharArray())

    @Test
    fun list_withTheSamePasswordAgain_doesNotReadTheArchiveAgain() = runTest {
        val archive = lockedAlbum()
        archives.list(archive, password = "secret".toCharArray())
        archive.setReadable(false)

        val inside = try {
            archives.list(archive, "sub", "secret".toCharArray())
        } finally {
            archive.setReadable(true)
        }

        assertEquals(listOf("sub/a.png"), inside.entries.map { it.path })
    }

    @Test
    fun list_withAWrongPasswordAfterTheRightOneWasListed_reportsWrongPassword() = runTest {
        val archive = lockedAlbum()
        archives.list(archive, password = "secret".toCharArray())

        val listing = archives.list(archive, "sub", "guess".toCharArray())

        assertEquals(ArchiveFailure.WRONG_PASSWORD, listing.failureReason)
        assertEquals(emptyList<ArchiveEntry>(), listing.entries)
    }

    @Test
    fun list_withNoPasswordAfterTheRightOneWasListed_reportsPasswordRequired() = runTest {
        val archive = lockedAlbum()
        archives.list(archive, password = "secret".toCharArray())

        val listing = archives.list(archive, "sub")

        assertEquals(ArchiveFailure.PASSWORD_REQUIRED, listing.failureReason)
        assertEquals(emptyList<ArchiveEntry>(), listing.entries)
    }

    @Test
    fun list_withAPasswordAfterAnEditThatKeepsTheSizeAndTime_showsTheEdit() = runTest {
        val archive = ArchiveFixtures.buildTar(File(tempFolder.newFolder(), "album.tar"), mapOf("big.bin" to payload(64), "sub/a.txt" to payload(3)))
        archives.edit(archive, listOf(ArchiveEdit.Rename("sub/a.txt", "b.txt"))).getOrThrow()
        val length = archive.length()
        val modified = archive.lastModified()
        archives.list(archive, "sub", "unused".toCharArray())

        archives.edit(archive, listOf(ArchiveEdit.Rename("sub/b.txt", "c.txt"))).getOrThrow()
        archive.setLastModified(modified)

        assertEquals(length, archive.length())
        assertEquals(listOf("sub/c.txt"), archives.list(archive, "sub", "unused".toCharArray()).entries.map { it.path })
    }

    @Test
    fun list_afterTheArchiveWasReplaced_showsTheNewEntries() = runTest {
        val archive = album()
        val modified = archive.lastModified()
        archives.list(archive)

        ArchiveFixtures.buildTarGz(archive, mapOf("other.txt" to payload(5))).setLastModified(modified + 10_000L)

        assertEquals(listOf("other.txt"), archives.list(archive).entries.map { it.path })
    }

    @Test
    fun list_afterAnEditThatKeepsTheSizeAndTime_showsTheEdit() = runTest {
        val archive = album()
        val modified = archive.lastModified()
        archives.list(archive, "sub")

        archives.edit(archive, listOf(ArchiveEdit.Rename("sub/a.txt", "b.txt"))).getOrThrow()
        archive.setLastModified(modified)

        assertEquals(listOf("sub/b.txt"), archives.list(archive, "sub").entries.map { it.path })
    }
}
