package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.test.runTest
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
class FileOperationRepositoryArchiveStreamingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val repository = FileOperationRepository(context, archives)

    @Test
    fun copyArchivedFolder_writesItsFilesUnderTheFolderName() = runTest {
        val a = payload(COPY_BUFFER_BYTES + 3, seed = 1)
        val b = payload(50, seed = 2)
        val archive = ArchiveFixtures.buildZip(
            tempFolder.newFile("pack.zip"),
            mapOf("docs/a.bin" to a, "docs/sub/b.bin" to b, "top.txt" to payload(5)),
        )
        val destination = tempFolder.newFolder("out")

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Archived(archive, "docs")),
            OperationDestination.Directory(destination),
        ).single()

        assertTrue("copy failed: ${outcome.error}", outcome.succeeded)
        assertArrayEquals(a, File(destination, "docs/a.bin").readBytes())
        assertArrayEquals(b, File(destination, "docs/sub/b.bin").readBytes())
        assertFalse(File(destination, "top.txt").exists())
    }

    @Test
    fun copyArchivedFile_streamsOutOfTheArchiveInBufferSizedSteps() = runTest {
        val bytes = payload(COPY_BUFFER_BYTES * 3 + 11)
        val archive = ArchiveFixtures.buildTarGz(tempFolder.newFile("pack.tar.gz"), mapOf("clips/big.bin" to bytes))
        val destination = tempFolder.newFolder("out")
        val log = ProgressLog()
        val meter = TransferMeter(bytes.size.toLong(), 1, log::record)

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Archived(archive, "clips/big.bin")),
            OperationDestination.Directory(destination),
            meter = meter,
        ).single()

        assertTrue("copy failed: ${outcome.error}", outcome.succeeded)
        assertEquals(bytes.size.toLong(), meter.progress.bytesDone)
        assertTrue("every step must fit one buffer, steps=${log.steps}", log.steps.all { it in 1..COPY_BUFFER_BYTES })
        assertArrayEquals(bytes, File(destination, "big.bin").readBytes())
    }

    @Test
    fun copyArchivedFile_cancelledMidway_leavesNoPartialFileAndKeepsTheArchive() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("pack.zip"), mapOf("big.bin" to payload(COPY_BUFFER_BYTES * 4)))
        val before = archive.readBytes()
        val destination = tempFolder.newFolder("out")

        val cancelled = cancelWhen({ it.bytesDone > 0 }) { meter ->
            repository.copyOrMove(
                listOf(FileOperationSource.Archived(archive, "big.bin")),
                OperationDestination.Directory(destination),
                move = true,
                meter = meter,
            )
        }

        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
        assertTrue("the copy must stop when cancelled", cancelled)
        assertArrayEquals(before, archive.readBytes())
    }

    @Test
    fun pasteIntoArchive_streamsThePastedFileAndKeepsTheOtherEntries() = runTest {
        val kept = payload(64, seed = 7)
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("box.zip"), mapOf("keep.bin" to kept))
        val bytes = payload(COPY_BUFFER_BYTES * 3 + 5)
        val source = tempFolder.newFile("big.bin").apply { writeBytes(bytes) }
        val log = ProgressLog()
        val meter = TransferMeter(bytes.size.toLong(), 1, log::record)

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(source)),
            OperationDestination.ArchiveDirectory(archive, ""),
            meter = meter,
        ).single()

        assertTrue("paste failed: ${outcome.error}", outcome.succeeded)
        assertEquals(bytes.size.toLong(), meter.progress.bytesDone)
        assertEquals(1, meter.progress.filesDone)
        assertTrue("every step must fit one buffer, steps=${log.steps}", log.steps.all { it in 1..COPY_BUFFER_BYTES })
        assertArrayEquals(bytes, archives.open(archive, "big.bin"))
        assertArrayEquals(kept, archives.open(archive, "keep.bin"))
    }

    @Test
    fun moveIntoArchive_cancelledMidway_leavesTheArchiveAndTheSourceAsTheyWere() = runTest {
        val shelf = tempFolder.newFolder("shelf")
        val archive = ArchiveFixtures.buildTar(File(shelf, "box.tar"), mapOf("keep.bin" to payload(64)))
        val before = archive.readBytes()
        val bytes = payload(COPY_BUFFER_BYTES * 4)
        val source = tempFolder.newFile("big.bin").apply { writeBytes(bytes) }

        val cancelled = cancelWhen({ it.bytesDone > 0 }) { meter ->
            repository.copyOrMove(
                listOf(FileOperationSource.Local(source)),
                OperationDestination.ArchiveDirectory(archive, ""),
                move = true,
                meter = meter,
            )
        }

        assertArrayEquals(before, archive.readBytes())
        assertEquals(listOf("box.tar"), shelf.list().orEmpty().toList())
        assertTrue("the paste must stop when cancelled", cancelled)
        assertArrayEquals(bytes, source.readBytes())
    }

    @Test
    fun moveFolderIntoArchive_aFileThatArrivesOrGrowsMeanwhile_staysAtTheSource() = runTest {
        val archive = ArchiveFixtures.buildZip(tempFolder.newFile("box.zip"), mapOf("keep.bin" to payload(64)))
        val folder = tempFolder.newFolder("camera")
        listOf("1.jpg", "2.jpg").forEach { File(folder, it).writeText("taken before") }
        val grown = mutableListOf<String>()
        val meter = TransferMeter { progress ->
            if (progress.filesDone == 1 && grown.isEmpty()) {
                File(folder, "3.jpg").writeText("taken during the move")
                grown += checkNotNull(progress.currentName)
                File(folder, grown.single()).appendText(" and edited")
            }
        }

        val outcome = repository.copyOrMove(
            listOf(FileOperationSource.Local(folder)),
            OperationDestination.ArchiveDirectory(archive, ""),
            move = true,
            meter = meter,
        ).single()

        assertEquals(
            mapOf("3.jpg" to "taken during the move", grown.single() to "taken before and edited"),
            folder.listFiles().orEmpty().associate { it.name to it.readText() },
        )
        assertEquals(setOf("camera/1.jpg", "camera/2.jpg"), archives.list(archive, "camera").entries.map { it.path }.toSet())
        assertEquals("복사했지만 원래 위치에 남은 파일이 있습니다", outcome.error)
    }
}
