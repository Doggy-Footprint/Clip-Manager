package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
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
class FileOperationRepositoryExtractTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository = FileOperationRepository(context, ArchiveRepository())

    @Test
    fun extract_unpacksEveryEntryIntoAFolderNamedAfterTheArchive() = runTest {
        val dir = tempFolder.newFolder("plain")
        val big = payload(COPY_BUFFER_BYTES + 7, seed = 1)
        val archive = ArchiveFixtures.buildZip(File(dir, "bundle.zip"), mapOf("a.txt" to payload(5, seed = 2), "sub/big.bin" to big))

        val folder = repository.extract(archive, password = null).getOrThrow().folder

        assertEquals(File(dir, "bundle"), folder)
        assertArrayEquals(payload(5, seed = 2), File(folder, "a.txt").readBytes())
        assertArrayEquals(big, File(folder, "sub/big.bin").readBytes())
        assertEquals(setOf("bundle.zip", "bundle"), dir.list().orEmpty().toSet())
    }

    @Test
    fun extract_dropsTheWholeArchiveSuffixFromTheFolderName() = runTest {
        val dir = tempFolder.newFolder("suffixes")
        val archives = listOf(
            ArchiveFixtures.buildTarGz(File(dir, "clips.tar.gz"), mapOf("x.txt" to payload(3))),
            ArchiveFixtures.buildTarXz(File(dir, "notes.TAR.XZ"), mapOf("x.txt" to payload(3))),
            ArchiveFixtures.build7z(File(dir, "pics.7z"), mapOf("x.txt" to payload(3))),
            ArchiveFixtures.buildZip(File(dir, "comic.cbz"), mapOf("001.png" to payload(3))),
        )

        val folders = archives.map { repository.extract(it, password = null).getOrThrow().folder.name }

        assertEquals(listOf("clips", "notes", "pics", "comic"), folders)
    }

    @Test
    fun extract_whenTheFolderNameIsTaken_picksTheNextFreeNameTheWayCopiesDo() = runTest {
        val dir = tempFolder.newFolder("taken")
        File(dir, "my.trip").mkdir()
        File(dir, "my.trip (2)").mkdir()
        val archive = ArchiveFixtures.buildZip(File(dir, "my.trip.zip"), mapOf("a.txt" to payload(4)))

        val folder = repository.extract(archive, password = null).getOrThrow().folder

        assertEquals("my.trip (3)", folder.name)
        assertTrue(File(folder, "a.txt").isFile)
        assertEquals(emptyList<String>(), File(dir, "my.trip").list().orEmpty().toList())
    }

    @Test
    fun extract_reportsProgressAgainstTheWholeArchive() = runTest {
        val dir = tempFolder.newFolder("progress")
        val a = payload(COPY_BUFFER_BYTES * 2 + 1, seed = 3)
        val b = payload(10, seed = 4)
        val archive = ArchiveFixtures.buildZip(File(dir, "pack.zip"), mapOf("a.bin" to a, "deep/b.bin" to b))
        val log = ProgressLog()

        repository.extract(archive, password = null, onProgress = log::record).getOrThrow()

        val last = log.updates.last()
        assertEquals((a.size + b.size).toLong(), last.bytesTotal)
        assertEquals(2, last.filesTotal)
        assertEquals(last.bytesTotal, last.bytesDone)
        assertEquals(2, last.filesDone)
    }

    @Test
    fun extract_cancelledMidway_leavesOnlyTheArchive() = runTest {
        val dir = tempFolder.newFolder("cancel")
        val archive = ArchiveFixtures.buildZip(File(dir, "big.zip"), mapOf("one.bin" to payload(COPY_BUFFER_BYTES * 8), "two.bin" to payload(9)))
        lateinit var job: Job

        job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            repository.extract(archive, password = null) { if (it.bytesDone > 0) job.cancel() }
        }
        job.start()
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(listOf("big.zip"), dir.list().orEmpty().toList())
    }

    @Test
    fun extract_encrypted_needsTheRightPassword() = runTest {
        val dir = tempFolder.newFolder("encrypted")
        val secret = "s3cret".toCharArray()
        val archive = ArchiveFixtures.buildZip(File(dir, "locked.zip"), mapOf("inside.txt" to payload(6, seed = 5)), password = secret)

        val withoutPassword = repository.extract(archive, password = null).exceptionOrNull()
        val withWrongPassword = repository.extract(archive, password = "nope".toCharArray()).exceptionOrNull()
        val folder = repository.extract(archive, password = secret).getOrThrow().folder

        assertEquals(ArchiveFailure.PASSWORD_REQUIRED, (withoutPassword as ArchiveException).failure)
        assertEquals(ArchiveFailure.WRONG_PASSWORD, (withWrongPassword as ArchiveException).failure)
        assertArrayEquals(payload(6, seed = 5), File(folder, "inside.txt").readBytes())
        assertEquals(setOf("locked.zip", "locked"), dir.list().orEmpty().toSet())
    }

    @Test
    fun claimName_acceptsAFreeNameAndRefusesTakenOrInvalidOnes() = runTest {
        val dir = tempFolder.newFolder("claim")
        File(dir, "taken.zip").writeText("x")

        assertEquals(NameChange.Done(File(dir, "fresh.zip")), repository.claimName(dir, " fresh.zip "))
        assertEquals(NameChange.AlreadyExists, repository.claimName(dir, "taken.zip"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.EMPTY), repository.claimName(dir, "  "))
        assertEquals(NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER), repository.claimName(dir, "a/b.zip"))
        assertEquals(setOf("taken.zip"), dir.list().orEmpty().toSet())
    }
}
