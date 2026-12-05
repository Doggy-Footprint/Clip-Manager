package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.util.zip.ZipFile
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
class ZipCreateTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository = FileOperationRepository(context, ArchiveRepository())

    private fun album(): File = tempFolder.newFolder("album").apply {
        File(this, "a.bin").writeBytes(payload(COPY_BUFFER_BYTES * 3, seed = 1))
        File(this, "inner").mkdir()
        File(this, "inner/b.bin").writeBytes(payload(COPY_BUFFER_BYTES * 2 + 17, seed = 2))
    }

    @Test
    fun zip_cancelledMidWrite_leavesNoZipAndNoPartialBehind() = runTest {
        val source = album()
        val out = tempFolder.newFolder("out")
        val target = File(out, "album.zip")

        lateinit var job: Job
        job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            repository.zip(listOf(FileOperationSource.Local(source)), target) { if (it.bytesDone > COPY_BUFFER_BYTES) job.cancel() }
        }
        job.start()
        job.join()

        assertTrue("the zip must stop when cancelled", job.isCancelled)
        assertEquals(emptyList<String>(), out.list().orEmpty().toList())
    }

    @Test
    fun zip_reportsBytesUntilItReachesTheTotal() = runTest {
        val source = album()
        val target = File(tempFolder.newFolder("out"), "album.zip")
        val log = ProgressLog()

        repository.zip(listOf(FileOperationSource.Local(source)), target, log::record).getOrThrow()

        val total = COPY_BUFFER_BYTES * 5L + 17
        assertTrue("progress must move in steps, not once at the end: ${log.steps}", log.steps.size > 1)
        assertEquals(TransferProgress(total, total, 2, 2), log.updates.last().copy(currentName = null))
    }

    @Test
    fun zip_finished_opensWithEveryEntryIntact() = runTest {
        val source = album()
        val target = File(tempFolder.newFolder("out"), "album.zip")

        repository.zip(listOf(FileOperationSource.Local(source)), target) {}.getOrThrow()

        ZipFile(target).use { zip ->
            assertEquals(setOf("album/", "album/a.bin", "album/inner/", "album/inner/b.bin"), zip.entries().asSequence().map { it.name }.toSet())
            assertArrayEquals(File(source, "a.bin").readBytes(), zip.getInputStream(zip.getEntry("album/a.bin")).readBytes())
            assertArrayEquals(File(source, "inner/b.bin").readBytes(), zip.getInputStream(zip.getEntry("album/inner/b.bin")).readBytes())
        }
    }
}
