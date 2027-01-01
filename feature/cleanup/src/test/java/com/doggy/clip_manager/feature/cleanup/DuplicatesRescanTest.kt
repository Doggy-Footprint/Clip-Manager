package com.doggy.clip_manager.feature.cleanup

import androidx.lifecycle.SavedStateHandle
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.testing.repository.TestFileRepository
import com.doggy.clip_manager.core.testing.repository.TestStoredFileRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DuplicatesRescanTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val firstRead = CountDownLatch(1)
    private val otherRead = CountDownLatch(1)

    @Volatile
    private var holding = false

    @Volatile
    private var readBesideTheHeldOne = false

    private fun duplicates(): DuplicatesViewModel {
        val files = listOf("a.mp4", "b.mp4").map { File(folder.root, it).apply { writeBytes(ByteArray(OVER_A_MEGABYTE) { 7 }) } }
        val scanner = object : DuplicateScanner(TestStoredFileRepository(files.map { StoredFile(it, it.length(), it.lastModified()) })) {
            override fun read(file: File): InputStream {
                if (holding) {
                    readBesideTheHeldOne = true
                    otherRead.countDown()
                } else if (firstRead.count > 0) {
                    holding = true
                    firstRead.countDown()
                    otherRead.await(HELD_MS, TimeUnit.MILLISECONDS)
                    holding = false
                }
                return super.read(file)
            }
        }
        return DuplicatesViewModel(scanner, TestFileRepository(folder.root), SavedStateHandle())
    }

    @Test
    fun askingTwiceForAnotherSizeDuringASlowRead_neverRunsTwoScansAtOnce() {
        val viewModel = duplicates()
        viewModel.scan(ScanScope.OVER_ONE_MEGABYTE)
        awaitRunningMain(TIMEOUT_MS) { firstRead.count == 0L }

        repeat(2) {
            viewModel.scan(ScanScope.EVERY_SIZE)
            awaitRunningMain(TIMEOUT_MS) { true }
        }
        awaitRunningMain(TIMEOUT_MS) { viewModel.state.value.let { it.scope == ScanScope.EVERY_SIZE && it.phase == ScanPhase.Finished } }

        assertFalse(readBesideTheHeldOne)
        assertEquals(1, viewModel.state.value.shown.size)
    }

    private companion object {
        const val HELD_MS = 500L
        const val TIMEOUT_MS = 10_000L
    }
}
