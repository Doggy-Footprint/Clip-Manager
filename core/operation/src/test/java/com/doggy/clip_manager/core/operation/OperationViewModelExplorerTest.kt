package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.SourceFacts
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OperationViewModelExplorerTest {

    private val main = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(main)

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val viewModel by lazy {
        OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { System.currentTimeMillis() })
    }

    private fun awaitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() <= deadline) { "condition not met within ${timeoutMs}ms" }
            Thread.sleep(5)
        }
    }

    @Test
    fun showProperties_measuresEachSourceThenDismissClearsIt() {
        val folder = tempFolder.newFolder("album")
        File(folder, "a.jpg").writeBytes(ByteArray(40))
        File(folder, "nested").mkdir()
        val file = tempFolder.newFile("clip.mp4").apply { writeBytes(ByteArray(7)) }
        val sources = listOf(FileOperationSource.Local(folder), FileOperationSource.Local(file))

        viewModel.showProperties(sources)
        awaitUntil { viewModel.properties.value is PropertiesState.Measured }

        val measured = viewModel.properties.value as PropertiesState.Measured
        assertEquals(sources, measured.sources)
        assertEquals(SourceFacts.FolderFacts(40L, 1, 1, folder.lastModified()), measured.facts[0])
        assertEquals(SourceFacts.FileFacts(7L, file.lastModified()), measured.facts[1])

        viewModel.dismissProperties()

        assertNull(viewModel.properties.value)
    }

    @Test
    fun delete_offeringUndo_thenUndo_restoresTheFileWhereItWas() {
        val dir = tempFolder.newFolder("undo")
        val file = File(dir, "keep.txt").apply { writeText("data") }

        viewModel.delete(listOf(FileOperationSource.Local(file)), offerUndo = true)
        awaitUntil { viewModel.undoableTrash.value.isNotEmpty() && !viewModel.busy.value }
        assertFalse(file.exists())

        viewModel.undoTrash(viewModel.undoableTrash.value)
        awaitUntil { file.exists() && !viewModel.busy.value }

        assertEquals("data", file.readText())
        assertTrue(viewModel.undoableTrash.value.isEmpty())
    }

    @Test
    fun delete_offeringUndo_withdrawsTheOfferOnceTheUndoWindowPasses() {
        val file = tempFolder.newFile("late.txt")

        viewModel.delete(listOf(FileOperationSource.Local(file)), offerUndo = true)
        awaitUntil { viewModel.undoableTrash.value.isNotEmpty() }
        main.scheduler.advanceTimeBy(UNDO_WINDOW_MS - 1)
        assertFalse(viewModel.undoableTrash.value.isEmpty())
        main.scheduler.advanceTimeBy(2)

        assertTrue(viewModel.undoableTrash.value.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun deleteOfferingShellUndo_offersTheUndoToTheShellAndNotToTheScreen() {
        val file = tempFolder.newFile("viewer.mp4")

        viewModel.deleteOfferingShellUndo(listOf(FileOperationSource.Local(file)))
        awaitUntil { viewModel.shellUndoableTrash.value.isNotEmpty() }

        assertEquals(listOf("viewer.mp4"), viewModel.shellUndoableTrash.value.map { it.name })
        assertTrue(viewModel.undoableTrash.value.isEmpty())
    }

    @Test
    fun deleteOfferingShellUndo_namesOnlyTheTrashedSources_andSaysTheFailureOverTheShell() {
        val kept = tempFolder.newFile("kept.pdf")
        val missing = FileOperationSource.Local(File(tempFolder.root, "renamed-away.pdf"))
        val seen = CopyOnWriteArrayList<FileOperationSource>()
        val watcher = CoroutineScope(main)
        watcher.launch { viewModel.trashed.collect { seen += it } }

        viewModel.deleteOfferingShellUndo(listOf(missing, FileOperationSource.Local(kept)))
        awaitUntil { !viewModel.busy.value && viewModel.shellMessage.value != null }
        watcher.cancel()

        assertEquals(listOf(FileOperationSource.Local(kept)), seen.toList())
        assertEquals("파일을 찾을 수 없습니다", viewModel.shellMessage.value)
        assertNull(viewModel.message.value)
    }

    @Test
    fun delete_withoutOfferingUndo_leavesNothingToUndo() {
        val file = tempFolder.newFile("gone.txt")

        viewModel.delete(listOf(FileOperationSource.Local(file)))
        awaitUntil { !file.exists() && !viewModel.busy.value }

        assertTrue(viewModel.undoableTrash.value.isEmpty())
    }

    @Test
    fun beginSelection_entersSelectionWithThatSourceOnceEvenWhenRepeated() {
        val a = FileOperationSource.Local(File("/storage/a.mp4"))
        val b = FileOperationSource.Local(File("/storage/b.mp4"))

        viewModel.beginSelection(a)
        viewModel.beginSelection(b)
        viewModel.beginSelection(a)

        assertTrue(viewModel.selectionMode.value)
        assertEquals(listOf(a, b), viewModel.selected.value)
    }

    @Test
    fun stage_withNamedSources_stagesOnlyThoseAndEndsTheSelection() {
        val a = FileOperationSource.Local(File("/storage/a.mp4"))
        val b = FileOperationSource.Local(File("/storage/b.mp4"))
        val c = FileOperationSource.Local(File("/storage/c.mp4"))
        viewModel.beginSelection(a)
        viewModel.beginSelection(b)

        viewModel.stage(move = true, sources = listOf(c))

        assertEquals(listOf(c), viewModel.staged.value)
        assertTrue(viewModel.stagedMove.value)
        assertFalse(viewModel.selectionMode.value)
        assertEquals(emptyList<FileOperationSource>(), viewModel.selected.value)
    }

    @Test
    fun stage_withoutNamedSources_stagesTheSelection() {
        val a = FileOperationSource.Local(File("/storage/a.mp4"))
        val b = FileOperationSource.Local(File("/storage/b.mp4"))
        viewModel.beginSelection(a)
        viewModel.beginSelection(b)

        viewModel.stage(move = false)

        assertEquals(listOf(a, b), viewModel.staged.value)
        assertFalse(viewModel.stagedMove.value)
        assertFalse(viewModel.selectionMode.value)
    }

    @Test
    fun selectAll_selectsEveryGivenSourceOnce() {
        val a = FileOperationSource.Local(File("/storage/a.mp4"))
        val b = FileOperationSource.Local(File("/storage/b.mp4"))
        viewModel.beginSelection(a)

        viewModel.selectAll(listOf(a, b, b))

        assertTrue(viewModel.selectionMode.value)
        assertEquals(listOf(a, b), viewModel.selected.value)
    }

    @Test
    fun selected_answersMembershipWithoutComparingAgainstEverySelectedSource() {
        val comparisons = AtomicInteger()
        val sources = (1..3000).map { FileOperationSource.Local(CountingFile("/storage/many/f$it.txt", comparisons)) }
        viewModel.selectAll(sources)
        val lastTen = sources.takeLast(10).map { FileOperationSource.Local(CountingFile(it.file.path, comparisons)) }
        comparisons.set(0)

        val found = lastTen.count { it in viewModel.selected.value }

        assertEquals(10, found)
        assertTrue("compared ${comparisons.get()} times for 10 lookups", comparisons.get() <= 20)
    }

    @Test
    fun toggle_onAHugeSelection_removesAndAddsBackOnlyThatSource() {
        val sources = (1..3000).map { FileOperationSource.Local(File("/storage/many/f$it.txt")) }
        viewModel.selectAll(sources)

        viewModel.toggle(sources[1500])
        assertEquals(2999, viewModel.selected.value.size)
        assertFalse(sources[1500] in viewModel.selected.value)

        viewModel.toggle(sources[1500])
        assertEquals(sources - sources[1500] + sources[1500], viewModel.selected.value)
    }
}

private class CountingFile(path: String, private val comparisons: AtomicInteger) : File(path) {
    override fun equals(other: Any?): Boolean {
        comparisons.incrementAndGet()
        return super.equals(other)
    }

    override fun hashCode(): Int = super.hashCode()
}
