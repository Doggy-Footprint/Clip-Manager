package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.junit.After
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
class OperationViewModelWorkTest {

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val trashCalls = AtomicInteger()
    private val trashHeld = CountDownLatch(1)
    private val trashGoesOn = CountDownLatch(1)
    private var holdTrashCall = 0

    private val viewModel by lazy {
        val trash = TrashRepository(context, archives) {
            if (trashCalls.incrementAndGet() == holdTrashCall) {
                trashHeld.countDown()
                trashGoesOn.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            }
            System.currentTimeMillis()
        }
        viewModels.track(OperationViewModel(FileOperationRepository(context, archives), trash))
    }

    @After
    fun releaseHeldTrash() = trashGoesOn.countDown()

    private fun awaitTrashHeld() = awaitRunningMain(TIMEOUT_MS) { trashHeld.count == 0L }

    private fun files(vararg names: String): List<File> {
        val dir = tempFolder.newFolder()
        return names.map { File(dir, it).apply { writeText(it) } }
    }

    private fun List<File>.sources() = map { FileOperationSource.Local(it) }

    private fun transfersShownBy(start: () -> Unit): List<TransferProgress?> {
        val shown = Collections.synchronizedList(mutableListOf<TransferProgress?>())
        val watcher = CoroutineScope(Dispatchers.Unconfined).launch { viewModel.transfer.collect { shown += it } }
        start()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        watcher.cancel()
        return shown.toList()
    }

    private fun assertSaysDoneOnlyAfterItsEffects(start: () -> Unit) {
        val before = viewModel.refreshTick.value
        val seenWhenDone = mutableListOf<Pair<Int, List<FileOperationSource>>>()
        val watcher = CoroutineScope(Dispatchers.Unconfined).launch {
            viewModel.busy.drop(1).filter { !it }.collect { seenWhenDone += viewModel.refreshTick.value to viewModel.selected.value }
        }
        start()
        awaitRunningMain(TIMEOUT_MS) { seenWhenDone.isNotEmpty() && !viewModel.busy.value }
        watcher.cancel()
        assertTrue(viewModel.refreshTick.value > before)
        assertEquals(listOf(viewModel.refreshTick.value to viewModel.selected.value), seenWhenDone)
    }

    @Test
    fun delete_reportsEachItemThenStopsAfterTheOneInHandWhenCancelled() {
        val (first, second, third) = files("a.jpg", "b.jpg", "c.jpg")
        holdTrashCall = 2

        viewModel.delete(listOf(first, second, third).sources(), offerUndo = true)
        awaitTrashHeld()

        assertEquals(TransferKind.DELETE, viewModel.transferKind.value)
        assertEquals(TransferProgress(filesDone = 1, filesTotal = 3, currentName = "b.jpg"), viewModel.transfer.value)
        viewModel.cancelTransfer()
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertFalse(first.exists())
        assertFalse(second.exists())
        assertTrue(third.exists())
        assertNull(viewModel.transfer.value)
        assertEquals("취소됨, 완료 2건", viewModel.message.value)
        assertEquals(listOf("a.jpg", "b.jpg"), viewModel.undoableTrash.value.map { it.name })
    }

    @Test
    fun delete_whileAnotherJobRuns_isNotStarted() {
        val (held, other) = files("held.jpg", "other.jpg")
        holdTrashCall = 1
        viewModel.delete(listOf(held).sources())
        awaitTrashHeld()

        viewModel.delete(listOf(other).sources())
        assertEquals("다른 작업이 끝난 뒤에 다시 하세요", viewModel.message.value)
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertFalse(held.exists())
        assertTrue(other.exists())
    }

    @Test
    fun delete_whenDone_deselectsOnlyWhatItDeleted() {
        val (gone, kept) = files("gone.jpg", "kept.jpg")
        viewModel.beginSelection(FileOperationSource.Local(gone))
        viewModel.toggle(FileOperationSource.Local(kept))

        viewModel.delete(listOf(gone).sources())
        awaitRunningMain(TIMEOUT_MS) { !gone.exists() && !viewModel.busy.value }

        assertEquals(listOf(kept).sources(), viewModel.selected.value)
        assertTrue(viewModel.selectionMode.value)
    }

    @Test
    fun zip_showsItsProgressAndKeepsWhatWasSelectedMeanwhile() {
        val (zipped, picked) = files("zipped.jpg", "picked.jpg")
        val target = File(tempFolder.root, "out.zip")
        viewModel.beginSelection(FileOperationSource.Local(picked))

        val shown = transfersShownBy { viewModel.zip(listOf(zipped).sources(), target) }

        assertEquals(TransferKind.ZIP, viewModel.transferKind.value)
        assertTrue("shown=$shown", shown.any { it?.currentName == "out.zip" })
        assertTrue(target.isFile)
        assertNull(viewModel.transfer.value)
        assertEquals(listOf(picked).sources(), viewModel.selected.value)
    }

    @Test
    fun zip_whileAnotherJobRuns_isNotStarted() {
        val (held, zipped) = files("held.jpg", "zipped.jpg")
        val target = File(tempFolder.root, "late.zip")
        holdTrashCall = 1
        viewModel.delete(listOf(held).sources())
        awaitTrashHeld()

        viewModel.zip(listOf(zipped).sources(), target)
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertFalse(target.exists())
    }

    @Test
    fun emptyTrash_showsItIsWorkingUntilItEnds() {
        holdTrashCall = 1
        viewModel.emptyTrash(emptyList())
        awaitTrashHeld()

        assertEquals(TransferKind.EMPTY_TRASH, viewModel.transferKind.value)
        assertTrue(viewModel.transfer.value != null)
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        assertNull(viewModel.transfer.value)
    }

    @Test
    fun restore_namesTheEntryItBringsBack() {
        val (photo) = files("photo.jpg")
        viewModel.delete(listOf(photo).sources())
        awaitRunningMain(TIMEOUT_MS) { !photo.exists() && !viewModel.busy.value }
        viewModel.openTrash()
        awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.isNotEmpty() }

        holdTrashCall = trashCalls.get() + 1
        viewModel.restore(viewModel.trashEntries.value.single().id)
        awaitTrashHeld()

        assertEquals(TransferKind.RESTORE, viewModel.transferKind.value)
        assertEquals("photo.jpg", viewModel.transfer.value?.currentName)
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { photo.exists() && !viewModel.busy.value }
        assertNull(viewModel.transfer.value)
    }

    @Test
    fun delete_hasAskedForTheReloadAndDeselectedWhenItSaysItIsDone() {
        val (gone) = files("gone.jpg")
        viewModel.beginSelection(FileOperationSource.Local(gone))

        assertSaysDoneOnlyAfterItsEffects { viewModel.delete(listOf(gone).sources()) }
    }

    @Test
    fun zip_hasAskedForTheReloadAndDeselectedWhenItSaysItIsDone() {
        val (zipped) = files("zipped.jpg")
        viewModel.beginSelection(FileOperationSource.Local(zipped))

        assertSaysDoneOnlyAfterItsEffects { viewModel.zip(listOf(zipped).sources(), File(tempFolder.root, "done.zip")) }
    }

    @Test
    fun paste_hasAskedForTheReloadWhenItSaysItIsDone() {
        val (copied) = files("copied.jpg")
        viewModel.stage(move = false, sources = listOf(copied).sources())

        assertSaysDoneOnlyAfterItsEffects { viewModel.paste(OperationDestination.Directory(tempFolder.newFolder())) }
    }

    @Test
    fun restore_hasAskedForTheReloadWhenItSaysItIsDone() {
        val (photo) = files("photo.jpg")
        viewModel.delete(listOf(photo).sources())
        awaitRunningMain(TIMEOUT_MS) { !photo.exists() && !viewModel.busy.value }
        viewModel.openTrash()
        awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.isNotEmpty() }

        assertSaysDoneOnlyAfterItsEffects { viewModel.restore(viewModel.trashEntries.value.single().id) }
    }

    @Test
    fun undoTrash_hasAskedForTheReloadWhenItSaysItIsDone() {
        val (photo) = files("photo.jpg")
        viewModel.delete(listOf(photo).sources(), offerUndo = true)
        awaitRunningMain(TIMEOUT_MS) { !photo.exists() && !viewModel.busy.value }

        assertSaysDoneOnlyAfterItsEffects { viewModel.undoTrash(viewModel.undoableTrash.value) }
    }

    @Test
    fun undoTrash_whileAnotherJobRuns_leavesThatJobItsProgressAndItsCancelInPlace() {
        val (photo, first, second) = files("photo.jpg", "first.jpg", "second.jpg")
        viewModel.delete(listOf(photo).sources(), offerUndo = true)
        awaitRunningMain(TIMEOUT_MS) { !photo.exists() && !viewModel.busy.value }
        val undoable = viewModel.undoableTrash.value
        holdTrashCall = 2
        viewModel.delete(listOf(first, second).sources())
        awaitTrashHeld()
        val held = viewModel.transfer.value

        viewModel.undoTrash(undoable)
        awaitRunningMain(TIMEOUT_MS) { viewModel.message.value != null || !viewModel.busy.value }

        assertTrue(viewModel.busy.value)
        assertEquals(TransferKind.DELETE, viewModel.transferKind.value)
        assertEquals(held, viewModel.transfer.value)
        assertEquals("다른 작업 중이라 되돌리지 못했습니다. 휴지통에서 복원하세요", viewModel.message.value)
        viewModel.cancelTransfer()
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        assertFalse(first.exists())
        assertTrue(second.exists())
        assertFalse(photo.exists())
    }

    @Test
    fun undoTrash_showsItsOwnProgressUntilItEnds() {
        val (photo) = files("photo.jpg")
        viewModel.delete(listOf(photo).sources(), offerUndo = true)
        awaitRunningMain(TIMEOUT_MS) { !photo.exists() && !viewModel.busy.value }

        val shown = transfersShownBy { viewModel.undoTrash(viewModel.undoableTrash.value) }

        assertEquals(TransferKind.RESTORE, viewModel.transferKind.value)
        assertTrue("shown=$shown", shown.any { it?.currentName == "photo.jpg" })
        assertTrue(photo.exists())
        assertNull(viewModel.transfer.value)
    }

    @Test
    fun paste_whileAnotherJobRuns_saysWhyAndKeepsWhatIsStaged() {
        val (held, copied) = files("held.jpg", "copied.jpg")
        holdTrashCall = 1
        viewModel.delete(listOf(held).sources())
        awaitTrashHeld()

        viewModel.stage(move = false, sources = listOf(copied).sources())
        viewModel.paste(OperationDestination.Directory(tempFolder.newFolder()))

        assertEquals("다른 작업이 끝난 뒤에 다시 하세요", viewModel.message.value)
        assertEquals(listOf(copied).sources(), viewModel.staged.value)
        assertEquals(TransferKind.DELETE, viewModel.transferKind.value)
    }

    @Test
    fun deleteOfferingShellUndo_whileAnotherJobRuns_saysWhyOverTheAppAndReportsItDidNotStart() {
        val (held, viewed) = files("held.jpg", "viewed.mp4")
        holdTrashCall = 1
        viewModel.delete(listOf(held).sources())
        awaitTrashHeld()

        val started = viewModel.deleteOfferingShellUndo(listOf(viewed).sources())

        assertFalse(started)
        assertEquals("다른 작업이 끝난 뒤에 다시 하세요", viewModel.shellMessage.value)
        assertNull(viewModel.message.value)
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        assertTrue(viewed.exists())
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
