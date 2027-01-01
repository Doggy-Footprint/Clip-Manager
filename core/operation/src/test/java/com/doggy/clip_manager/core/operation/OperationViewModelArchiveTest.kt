package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.InvalidNameReason
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OperationViewModelArchiveTest {

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val viewModel by lazy {
        viewModels.track(OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { System.currentTimeMillis() }))
    }

    private fun zipOf(target: File, entries: Map<String, ByteArray>): File {
        ZipOutputStream(target.outputStream()).use { out ->
            entries.forEach { (path, bytes) ->
                out.putNextEntry(ZipEntry(path))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return target
    }

    private fun entriesOf(zip: File): Set<String> = ZipFile(zip).use { file -> file.entries().toList().map { it.name }.toSet() }

    @Test
    fun zip_withAChosenName_landsInTheFolderUnderThatName() = runTest {
        val dir = tempFolder.newFolder("zip-named")
        val clip = File(dir, "clip.mp4").apply { writeText("clip") }
        val tick = viewModel.refreshTick.value

        val change = viewModel.zip(listOf(FileOperationSource.Local(clip)), dir, " holiday ")
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value && viewModel.refreshTick.value > tick }

        val zip = File(dir, "holiday.zip")
        assertEquals(NameChange.Done(zip), change)
        assertEquals(setOf("clip.mp4"), entriesOf(zip))
        assertEquals(zip, viewModel.created.value)
    }

    @Test
    fun zip_toATakenOrInvalidName_writesNothing() = runTest {
        val dir = tempFolder.newFolder("zip-refused")
        val clip = File(dir, "clip.mp4").apply { writeText("clip") }
        File(dir, "taken.zip").writeText("keep")
        val sources = listOf(FileOperationSource.Local(clip))

        assertEquals(NameChange.AlreadyExists, viewModel.zip(sources, dir, "taken.zip"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.EMPTY), viewModel.zip(sources, dir, " "))
        assertEquals(NameChange.AlreadyExists, viewModel.zip(sources, dir, "taken"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.EMPTY), viewModel.zip(sources, dir, ".zip"))
        assertEquals(NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER), viewModel.zip(sources, dir, "a/b.zip"))

        assertEquals(setOf("clip.mp4", "taken.zip"), dir.list().orEmpty().toSet())
        assertEquals("keep", File(dir, "taken.zip").readText())
    }

    private fun chooseAWorkWithOneOfItsTracks(dir: File): File {
        val work = zipOf(File(dir, "work.zip"), mapOf("01.mp3" to Random(1).nextBytes(4096), "02.mp3" to Random(2).nextBytes(4096)))
        val loose = File(dir, "loose.mp3").apply { writeText("loose") }
        viewModel.selectAll(listOf(FileOperationSource.Archived(work, "01.mp3"), FileOperationSource.Local(work), FileOperationSource.Local(loose)))
        return work
    }

    @Test
    fun delete_anArchiveTogetherWithATrackInIt_putsTheWholeArchiveInTheTrash() {
        val work = chooseAWorkWithOneOfItsTracks(tempFolder.newFolder("delete-both"))

        viewModel.delete(viewModel.selected.value, offerUndo = true)
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertEquals(listOf("work.zip", "loose.mp3"), viewModel.undoableTrash.value.map { it.name })
        assertEquals(emptyList<FileOperationSource>(), viewModel.selected.value)
        viewModel.undoTrash(viewModel.undoableTrash.value)
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        assertEquals(setOf("01.mp3", "02.mp3"), entriesOf(work))
    }

    @Test
    fun move_anArchiveTogetherWithATrackInIt_movesTheWholeArchive() {
        val work = chooseAWorkWithOneOfItsTracks(tempFolder.newFolder("move-both"))
        val target = tempFolder.newFolder("move-target")

        viewModel.stage(move = true)
        viewModel.paste(OperationDestination.Directory(target))
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertEquals(setOf("work.zip", "loose.mp3"), target.list().orEmpty().toSet())
        assertEquals(setOf("01.mp3", "02.mp3"), entriesOf(File(target, work.name)))
    }

    @Test
    fun copy_anArchiveTogetherWithATrackInIt_copiesBoth() {
        chooseAWorkWithOneOfItsTracks(tempFolder.newFolder("copy-both"))
        val target = tempFolder.newFolder("copy-target")

        viewModel.stage(move = false)
        viewModel.paste(OperationDestination.Directory(target))
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertEquals(setOf("01.mp3", "work.zip", "loose.mp3"), target.list().orEmpty().toSet())
    }

    @Test
    fun delete_aFolderTogetherWithAFileInIt_asksForTheFolderOnly() {
        val dir = tempFolder.newFolder("delete-folder")
        val inside = File(File(dir, "kept/deep").apply { mkdirs() }, "a.mp4").apply { writeText("a") }
        val beside = File(dir, "kept.mp4").apply { writeText("b") }

        viewModel.delete(listOf(FileOperationSource.Local(inside), FileOperationSource.Local(File(dir, "kept")), FileOperationSource.Local(beside)), offerUndo = true)
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertEquals(listOf("kept", "kept.mp4"), viewModel.undoableTrash.value.map { it.name })
        assertNull(viewModel.message.value)
    }

    @Test
    fun extract_createsTheFolderBesideTheArchiveAndRevealsIt() {
        val dir = tempFolder.newFolder("extract")
        val photo = Random(1).nextBytes(4096)
        val archive = zipOf(File(dir, "bundle.zip"), mapOf("photo.jpg" to photo, "notes/a.txt" to "a".toByteArray()))

        viewModel.extract(archive)
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        val folder = File(dir, "bundle")
        assertArrayEquals(photo, File(folder, "photo.jpg").readBytes())
        assertEquals("a", File(folder, "notes/a.txt").readText())
        assertEquals(folder, viewModel.created.value)
        assertEquals(ExtractedArchive(archive, folder), viewModel.extracted.value)
        assertNull(viewModel.transfer.value)
        assertNull(viewModel.passwordRequest.value)
    }

    @Test
    fun extract_thatFails_offersNoArchiveToDelete_notEvenTheOneBefore() {
        val dir = tempFolder.newFolder("extract-broken")
        viewModel.extract(zipOf(File(dir, "good.zip"), mapOf("a.txt" to "a".toByteArray())))
        awaitRunningMain(TIMEOUT_MS) { viewModel.extracted.value != null && !viewModel.busy.value }

        viewModel.extract(File(dir, "broken.zip").apply { writeText("not a zip") })
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value && viewModel.message.value != null }

        assertNull(viewModel.extracted.value)
    }

    @Test
    fun extract_whenTheFolderExists_usesTheNextFreeName() {
        val dir = tempFolder.newFolder("extract-taken")
        File(dir, "bundle").mkdir()
        val archive = zipOf(File(dir, "bundle.zip"), mapOf("a.txt" to "a".toByteArray()))

        viewModel.extract(archive)
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertEquals(File(dir, "bundle (2)"), viewModel.created.value)
        assertEquals("a", File(dir, "bundle (2)/a.txt").readText())
        assertEquals(emptyList<String>(), File(dir, "bundle").list().orEmpty().toList())
    }

    @Test
    fun zip_showsItsBytesAndCancelLeavesNoZip() {
        val dir = tempFolder.newFolder("zip-cancel")
        val huge = File(dir, "huge.bin").apply { writeBytes(Random(3).nextBytes(32 * 1024 * 1024)) }

        viewModel.zip(listOf(FileOperationSource.Local(huge)), File(dir, "huge.zip"))
        awaitRunningMain(TIMEOUT_MS) { (viewModel.transfer.value?.bytesDone ?: 0L) > 0L }
        assertEquals(TransferKind.ZIP, viewModel.transferKind.value)
        assertEquals(huge.length(), viewModel.transfer.value?.bytesTotal)
        viewModel.cancelTransfer()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value && viewModel.message.value != null }

        assertEquals(listOf("huge.bin"), dir.list().orEmpty().toList())
        assertNull(viewModel.transfer.value)
        assertNull(viewModel.created.value)
        assertTrue("message=${viewModel.message.value}", viewModel.message.value.orEmpty().contains("취소"))
    }

    @Test
    fun extract_runsAsAnExtractionTransferThatCancelRemovesCompletely() {
        val dir = tempFolder.newFolder("extract-cancel")
        val archive = zipOf(File(dir, "huge.zip"), mapOf("huge.bin" to Random(2).nextBytes(32 * 1024 * 1024)))

        viewModel.extract(archive)
        awaitRunningMain(TIMEOUT_MS) { (viewModel.transfer.value?.bytesDone ?: 0L) > 0L }
        assertEquals(TransferKind.EXTRACT, viewModel.transferKind.value)
        viewModel.cancelTransfer()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value && viewModel.message.value != null }

        assertEquals(listOf("huge.zip"), dir.list().orEmpty().toList())
        assertNull(viewModel.extracted.value)
        assertNull(viewModel.transfer.value)
        assertNull(viewModel.created.value)
        assertTrue("message=${viewModel.message.value}", viewModel.message.value.orEmpty().contains("취소"))
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
