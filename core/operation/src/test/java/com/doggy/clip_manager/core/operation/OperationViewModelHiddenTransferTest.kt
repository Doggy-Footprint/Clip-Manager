package com.doggy.clip_manager.core.operation

import android.content.Context
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OperationViewModelHiddenTransferTest {

    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val trashGoesOn = CountDownLatch(1)
    private var serviceStarts = 0
    private val watch = TransferWatch { serviceStarts++ }

    private val viewModel by lazy {
        val trash = TrashRepository(context, archives) {
            trashGoesOn.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            System.currentTimeMillis()
        }
        viewModels.track(OperationViewModel(FileOperationRepository(context, archives), trash, watch = watch))
    }

    @After
    fun letGo() {
        trashGoesOn.countDown()
        TestConsentContentProvider.reset()
    }

    private fun afterAWhile() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SHOW_AFTER_MILLIS))

    private fun awaitIdle() = awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

    private fun source(name: String) = FileOperationSource.Local(tempFolder.newFile(name).apply { writeText("new $name") })

    private fun pasteHidden(vararg names: String, taken: String): File {
        val target = tempFolder.newFolder("target")
        File(target, taken).writeText("old")
        viewModel.stage(move = false, sources = names.map(::source))
        viewModel.paste(OperationDestination.Directory(target))
        viewModel.hideTransfer()
        return target
    }

    @Test
    fun aConflictInAHiddenTransfer_isAskedOverTheApp_andTheResultIsToldThere() {
        val target = pasteHidden("free.txt", "taken.txt", taken = "taken.txt")
        assertTrue(viewModel.transferHidden.value)

        awaitRunningMain(TIMEOUT_MS) { viewModel.shellConflict.value != null }
        assertNull(viewModel.conflict.value)
        assertFalse(viewModel.transferHidden.value)
        viewModel.resolveConflict(ConflictPolicy.SKIP, applyRemaining = false)
        awaitRunningMain(TIMEOUT_MS) { viewModel.shellMessage.value != null }

        assertEquals("‘target’ 폴더에 1개를 복사했습니다, 건너뜀 1건", viewModel.shellMessage.value)
        assertNull(viewModel.message.value)
        assertNull(viewModel.shellConflict.value)
        assertEquals("old", File(target, "taken.txt").readText())
    }

    @Test
    fun cancellingTheConflictOfAHiddenTransfer_endsItAndSaysSoOverTheApp() {
        pasteHidden("free.txt", "taken.txt", taken = "taken.txt")
        awaitRunningMain(TIMEOUT_MS) { viewModel.shellConflict.value != null }

        viewModel.cancelConflict()

        assertEquals("취소됨, ‘target’ 폴더에 1개를 복사했습니다", viewModel.shellMessage.value)
        assertNull(viewModel.shellConflict.value)
        assertFalse(viewModel.busy.value)
    }

    @Test
    fun theTransferAfterAHiddenOne_startsInItsDialogAgain() {
        pasteHidden("free.txt", taken = "other.txt")
        awaitIdle()

        viewModel.emptyTrash()

        assertTrue(viewModel.busy.value)
        assertFalse(viewModel.transferHidden.value)
    }

    @Test
    fun renamingDuringAHiddenDelete_isRefusedSoThatNoOtherFileTakesTheName() {
        val (first, second, keeper) = listOf("1.jpg", "2.jpg", "3.jpg").map(::source)
        viewModel.delete(listOf(first, second), offerUndo = true)
        viewModel.hideTransfer()

        val during = runBlocking { listOf(viewModel.rename(second.file, "old.jpg"), viewModel.rename(keeper.file, "2.jpg")) }
        trashGoesOn.countDown()
        awaitIdle()

        assertEquals(listOf(NameChange.Busy, NameChange.Busy), during)
        assertEquals(listOf("3.jpg"), tempFolder.root.listFiles().orEmpty().filter { it.isFile }.map { it.name })
        assertEquals(NameChange.Done(File(tempFolder.root, "2.jpg")), runBlocking { viewModel.rename(keeper.file, "2.jpg") })
    }

    @Test
    fun hideTransfer_withNothingRunning_hidesNothing() {
        viewModel.hideTransfer()

        assertFalse(viewModel.transferHidden.value)
    }

    @Test
    fun aDeleteHiddenWhileItRuns_offersItsUndoOverTheApp() {
        viewModel.delete(listOf(source("photo.jpg")), offerUndo = true)
        viewModel.hideTransfer()
        trashGoesOn.countDown()
        awaitIdle()

        assertEquals(listOf("photo.jpg"), viewModel.shellUndoableTrash.value.map { it.name })
        assertTrue(viewModel.undoableTrash.value.isEmpty())
    }

    @Test
    fun aLongTransfer_isWatchedFromItsFirstHalfSecondToItsEnd() {
        viewModel.delete(listOf(source("photo.jpg")))
        assertNull(watch.status.value)

        afterAWhile()
        val running = TransferProgress(filesTotal = 1, currentName = "photo.jpg")
        assertEquals(TransferStatus.Running(TransferKind.DELETE, running, pace = null), watch.status.value)
        assertEquals(1, serviceStarts)
        trashGoesOn.countDown()
        awaitIdle()

        assertEquals(TransferStatus.Ended(TransferKind.DELETE, message = null), watch.status.value)
    }

    @Test
    fun aShortTransfer_startsNoService() {
        trashGoesOn.countDown()
        viewModel.delete(listOf(source("photo.jpg")))
        awaitIdle()
        afterAWhile()

        assertEquals(0, serviceStarts)
        assertNull(watch.status.value)
    }

    @Test
    fun aWatchedTransferThatNeedsConsent_waitsForTheAnswer_andThenGoesOn() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        val uri = TestConsentContentProvider.register("asks", "payload".toByteArray())
        viewModel.delete(listOf(source("photo.jpg"), FileOperationSource.Content(uri.toString(), "asks.bin")))
        afterAWhile()
        trashGoesOn.countDown()

        awaitRunningMain(TIMEOUT_MS) { viewModel.consentRequest.value != null }
        assertEquals(TransferStatus.NeedsAnswer(TransferKind.DELETE), watch.status.value)
        viewModel.onConsentResult(granted = true)
        awaitIdle()

        assertEquals(TransferStatus.Ended(TransferKind.DELETE, message = null), watch.status.value)
        assertFalse(TestConsentContentProvider.stillPresent("asks"))
    }

    @Test
    fun aRefusedConsent_isStillToldWhenTheRestOfTheDeleteEnds() {
        Robolectric.buildContentProvider(TestConsentContentProvider::class.java).create(TestConsentContentProvider.AUTHORITY)
        val uri = TestConsentContentProvider.register("refused", "payload".toByteArray())
        val photo = source("photo.jpg")
        viewModel.delete(listOf(FileOperationSource.Content(uri.toString(), "refused.bin"), photo))
        afterAWhile()
        trashGoesOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { viewModel.consentRequest.value != null }

        viewModel.onConsentResult(granted = false)
        awaitIdle()

        assertFalse(photo.file.exists())
        assertTrue(TestConsentContentProvider.stillPresent("refused"))
        assertEquals(TransferStatus.Ended(TransferKind.DELETE, "권한 동의가 거부되었습니다"), watch.status.value)
    }

    @Test
    fun cancelFromTheWatch_stopsTheTransferAfterTheItemInHand() {
        val (first, second) = listOf(source("first.jpg"), source("second.jpg"))
        viewModel.delete(listOf(first, second))
        afterAWhile()

        watch.cancel()
        trashGoesOn.countDown()
        awaitIdle()

        assertFalse(first.file.exists())
        assertTrue(second.file.exists())
        assertEquals(TransferStatus.Ended(TransferKind.DELETE, "취소됨, 완료 1건"), watch.status.value)
    }

    @Test
    fun aViewModelThatGoesAway_leavesNothingToWatch() {
        val store = ViewModelStore()
        ViewModelProvider(store, viewModelFactory { initializer { viewModel } })[OperationViewModel::class.java].delete(listOf(source("photo.jpg")))
        afterAWhile()

        store.clear()
        assertNull(watch.status.value)
        trashGoesOn.countDown()
        awaitIdle()

        assertNull(watch.status.value)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
