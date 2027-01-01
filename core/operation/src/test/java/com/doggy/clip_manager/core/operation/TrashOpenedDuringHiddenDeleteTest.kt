package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashOpenedDuringHiddenDeleteTest {
    @get:Rule
    val viewModels = EndViewModelsRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val goOn = CountDownLatch(1)
    private val secondDelete = CountDownLatch(1)
    private val asked = AtomicInteger()

    @After
    fun letGo() = goOn.countDown()

    private val trash = TrashRepository(context, ArchiveRepository()) {
        if (asked.incrementAndGet() == 2) {
            secondDelete.countDown()
            goOn.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
        System.currentTimeMillis()
    }

    private fun namesInTrash() = runBlocking { trash.list() }.map { it.name }

    private fun openTheTrashAfterTheFirstOfThree(): OperationViewModel {
        val viewModel = viewModels.track(OperationViewModel(FileOperationRepository(context, ArchiveRepository()), trash))
        viewModel.delete(listOf("a.jpg", "b.jpg", "c.jpg").map { FileOperationSource.Local(folder.newFile(it)) }, offerUndo = true)
        viewModel.hideTransfer()
        awaitRunningMain(TIMEOUT_MS) { secondDelete.count == 0L }
        viewModel.openTrash()
        awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.isNotEmpty() }
        assertEquals(listOf("a.jpg"), viewModel.trashEntries.value.map { it.name })
        return viewModel
    }

    @Test
    fun emptyingTheTrashAfterTheDeleteEnded_removesOnlyWhatItShowed() {
        val viewModel = openTheTrashAfterTheFirstOfThree()
        goOn.countDown()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }
        val shown = viewModel.trashEntries.value.map { it.name }

        viewModel.emptyTrash()
        awaitRunningMain(TIMEOUT_MS) { !viewModel.busy.value }

        assertEquals(listOf("a.jpg", "b.jpg", "c.jpg") - shown.toSet(), namesInTrash())
    }

    @Test
    fun theListShowsEveryFileOnceTheDeleteHasEnded() {
        val viewModel = openTheTrashAfterTheFirstOfThree()
        goOn.countDown()

        awaitRunningMain(TIMEOUT_MS) { viewModel.trashEntries.value.size == 3 }

        assertEquals(namesInTrash(), viewModel.trashEntries.value.map { it.name })
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
