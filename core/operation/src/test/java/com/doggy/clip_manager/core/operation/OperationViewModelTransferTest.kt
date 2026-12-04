package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.data.operation.TransferProgress
import com.doggy.clip_manager.core.data.operation.TrashRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import org.junit.After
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
class OperationViewModelTransferTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val viewModel by lazy {
        OperationViewModel(FileOperationRepository(context, archives), TrashRepository(context, archives) { System.currentTimeMillis() })
    }
    private val watcherThread = Executors.newSingleThreadExecutor()
    private val watcherLags = CountDownLatch(1)
    private val seen = CopyOnWriteArrayList<TransferProgress?>()

    @After
    fun stopWatching() {
        watcherLags.countDown()
        watcherThread.shutdownNow()
    }

    private fun watchTransfer() {
        watcherThread.execute { watcherLags.await() }
        CoroutineScope(watcherThread.asCoroutineDispatcher()).launch { viewModel.transfer.collect { seen += it } }
    }

    private fun awaitUntil(timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() <= deadline) { "condition not met within ${timeoutMs}ms" }
            Thread.sleep(5)
        }
    }

    private fun stage(move: Boolean, vararg files: File) {
        viewModel.enterSelection()
        files.forEach { viewModel.toggle(FileOperationSource.Local(it)) }
        viewModel.stage(move)
    }

    @Test
    fun paste_publishesProgressWithTheMeasuredTotalsThenClears() {
        val big = tempFolder.newFile("big.bin").apply { writeBytes(Random(1).nextBytes(3 * 256 * 1024 + 9)) }
        val small = tempFolder.newFile("small.bin").apply { writeBytes(Random(2).nextBytes(100)) }
        val destination = tempFolder.newFolder("dest")
        val total = big.length() + small.length()
        stage(move = false, big, small)
        watchTransfer()

        viewModel.paste(OperationDestination.Directory(destination))
        awaitUntil { !viewModel.busy.value }
        watcherLags.countDown()
        awaitUntil { seen.isNotEmpty() }

        val measured = seen.filterNotNull().filter { it.bytesTotal == total }
        assertTrue("progress must carry the measured totals, seen=$seen", measured.isNotEmpty() && measured.all { it.filesTotal == 2 })
        assertTrue("progress must never go back", measured.zipWithNext().all { (a, b) -> b.bytesDone >= a.bytesDone })
        assertNull(viewModel.transfer.value)
        assertArrayEquals(big.readBytes(), File(destination, "big.bin").readBytes())
    }

    @Test
    fun cancelTransfer_stopsThePasteKeepsTheSourceAndSaysSo() {
        val bytes = Random(3).nextBytes(32 * 1024 * 1024)
        val source = tempFolder.newFile("huge.bin").apply { writeBytes(bytes) }
        val destination = tempFolder.newFolder("dest")
        stage(move = false, source)

        viewModel.paste(OperationDestination.Directory(destination))
        viewModel.cancelTransfer()
        awaitUntil { !viewModel.busy.value && viewModel.message.value != null }

        assertEquals(emptyList<String>(), destination.list().orEmpty().toList())
        assertArrayEquals(bytes, source.readBytes())
        assertNull(viewModel.transfer.value)
        assertTrue("message=${viewModel.message.value}", viewModel.message.value.orEmpty().contains("취소"))
    }
}
