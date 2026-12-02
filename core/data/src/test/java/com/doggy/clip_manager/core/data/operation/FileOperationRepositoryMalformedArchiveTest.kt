package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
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
class FileOperationRepositoryMalformedArchiveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val repository = FileOperationRepository(context, ArchiveRepository())

    private fun unnamedEntryArchive(dir: File): File = File(dir, "stdin.7z").also { target ->
        javaClass.getResourceAsStream("/archives/unnamed-entry.7z")!!.use { input -> target.outputStream().use { input.copyTo(it) } }
    }

    @Test
    fun extract_anArchiveTheLibraryChokesOn_failsInsteadOfThrowing() = runTest {
        val dir = tempFolder.newFolder("shelf")
        val archive = unnamedEntryArchive(dir)

        val result = repository.extract(archive, password = null)

        assertTrue("extract must report the failure, got $result", result.isFailure)
        assertEquals(listOf("stdin.7z"), dir.list().orEmpty().toList())
    }

    @Test
    fun zip_ofAnEntryTheLibraryChokesOn_failsInsteadOfThrowing() = runTest {
        val archive = unnamedEntryArchive(tempFolder.newFolder("shelf"))
        val out = tempFolder.newFolder("out")

        val result = repository.zip(listOf(FileOperationSource.Archived(archive, "stdin")), File(out, "stdin.zip"))

        assertTrue("zip must report the failure, got $result", result.isFailure)
        assertEquals(emptyList<String>(), out.list().orEmpty().toList())
    }

    @Test
    fun extract_cancelled_throwsInsteadOfReturningAFailure() = runTest {
        val dir = tempFolder.newFolder("cancel")
        val archive = ArchiveFixtures.buildZip(File(dir, "big.zip"), mapOf("one.bin" to payload(COPY_BUFFER_BYTES * 4)))
        var returned: Result<File>? = null
        lateinit var job: Job

        job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            returned = repository.extract(archive, password = null) { if (it.bytesDone > 0) job.cancel() }
        }
        job.start()
        job.join()

        assertNull("a cancelled extract must not come back as a result", returned)
        assertEquals(listOf("big.zip"), dir.list().orEmpty().toList())
    }
}
