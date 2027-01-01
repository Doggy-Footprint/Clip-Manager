package com.doggy.clip_manager.core.data.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SourceReaderCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val archives = ArchiveRepository()
    private val viewerCache: File get() = File(context.cacheDir, "viewer_cache")

    @Before
    fun registerProvider() {
        TestMediaContentProvider.reset()
        Robolectric.buildContentProvider(TestMediaContentProvider::class.java).create(TestMediaContentProvider.AUTHORITY)
    }

    @After
    fun resetProvider() {
        TestMediaContentProvider.reset()
    }

    private fun cachedFiles(): List<File> = viewerCache.walkTopDown().filter { it.isFile }.toList()

    private fun photoZip(name: String = "photos.zip", bytes: ByteArray = "photo".toByteArray()): File =
        ArchiveFixtures.buildZip(File(tempFolder.root, name), mapOf("a.jpg" to bytes))

    @Test
    fun fileMadeForReading_isToldApartFromTheUsersOwn() = runTest {
        val reader = SourceReader(context, archives)
        val zip = photoZip()

        assertTrue(reader.isCopy(reader.localFile(FileOperationSource.Archived(zip, archives.list(zip).entries.first().path))))
        assertFalse(reader.isCopy(zip))
    }

    @Test
    fun askingWhetherAFileIsACopy_deletesNothing() {
        val left = File(viewerCache, "earlier/a.jpg").apply { parentFile?.mkdirs() }.apply { writeText("photo") }

        assertTrue(SourceReader(context, archives).isCopy(left))

        assertTrue(left.exists())
    }

    @Test
    fun localFile_ofTheSameArchivedEntryTwice_keepsOneCopy() = runTest {
        val reader = SourceReader(context, archives)
        val source = FileOperationSource.Archived(photoZip(), "a.jpg")

        val first = reader.localFile(source)
        val second = reader.localFile(source)

        assertEquals(first, second)
        assertEquals("photo", second.readText())
        assertEquals(listOf(second), cachedFiles())
    }

    @Test
    fun localFile_ofTheSameContentTwice_keepsOneCopy() = runTest {
        val uri = TestMediaContentProvider.register("doc", "big.pdf", "pdf bytes".toByteArray())
        val reader = SourceReader(context, archives)
        val source = FileOperationSource.Content(uri.toString(), "big.pdf")

        reader.localFile(source)
        val again = reader.localFile(source)

        assertEquals("big.pdf", again.name)
        assertEquals(listOf(again), cachedFiles())
    }

    @Test
    fun localFile_ofContentResavedInPlace_copiesTheNewBytes() = runTest {
        val reader = SourceReader(context, archives)
        val source = FileOperationSource.Content(TestMediaContentProvider.register("note", "note.txt", "v1".toByteArray(), 1_000L).toString(), "note.txt")
        reader.localFile(source)

        TestMediaContentProvider.register("note", "note.txt", "v2".toByteArray(), 2_000L)

        assertEquals("v2", reader.localFile(source).readText())
    }

    @Test
    fun localFile_ofContentThatChangedSize_copiesTheNewBytes() = runTest {
        val reader = SourceReader(context, archives)
        val source = FileOperationSource.Content(TestMediaContentProvider.register("note", "note.txt", "v1".toByteArray(), 1_000L).toString(), "note.txt")
        reader.localFile(source)

        TestMediaContentProvider.register("note", "note.txt", "longer v2".toByteArray(), 1_000L)

        assertEquals("longer v2", reader.localFile(source).readText())
    }

    @Test
    fun localFile_afterTheArchiveChanged_copiesTheNewBytes() = runTest {
        val reader = SourceReader(context, archives)
        val zip = photoZip()
        val before = reader.localFile(FileOperationSource.Archived(zip, "a.jpg"))
        zip.delete()
        photoZip(bytes = "edited photo".toByteArray()).setLastModified(zip.lastModified() + 10_000L)

        val after = reader.localFile(FileOperationSource.Archived(zip, "a.jpg"))

        assertNotEquals(before, after)
        assertEquals("edited photo", after.readText())
    }

    @Test
    fun localFile_ofContentCancelledMidCopy_stopsCopyingAndLeavesNoFile() = runBlocking {
        val fifo = File(tempFolder.root, "sent.zip")
        check(ProcessBuilder("mkfifo", fifo.path).start().waitFor() == 0)
        val source = FileOperationSource.Content(TestMediaContentProvider.registerStream("sent", fifo).toString(), "photos.zip")
        val fed = AtomicLong()
        val feeding = AtomicBoolean(true)
        val feeder = thread { feedEndlessly(fifo, fed, feeding) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val copy = scope.launch { SourceReader(context, archives).localFile(source) }
            withTimeout(10_000) { while (fed.get() < BYTES_FED_BEFORE_CANCEL) delay(5) }

            copy.cancel()
            val stopped = withTimeoutOrNull(2_000) { copy.join() } != null

            assertTrue("copy still running 2 s after cancel", stopped)
            assertEquals(emptyList<File>(), cachedFiles())
        } finally {
            feeding.set(false)
            feeder.join(10_000)
            scope.cancel()
        }
    }

    @Test
    fun localFile_inANewProcess_clearsCopiesAnEarlierOneLeft() = runTest {
        val left = File(viewerCache, "from-an-earlier-run/old.jpg").apply {
            parentFile?.mkdirs()
            writeText("old")
        }

        SourceReader(context, archives).localFile(FileOperationSource.Archived(photoZip(), "a.jpg"))

        assertFalse(left.exists())
        assertEquals(1, cachedFiles().size)
    }

    private fun feedEndlessly(fifo: File, fed: AtomicLong, feeding: AtomicBoolean) {
        val chunk = ByteArray(64 * 1024)
        try {
            FileOutputStream(fifo).use { out ->
                while (feeding.get()) {
                    out.write(chunk)
                    fed.addAndGet(chunk.size.toLong())
                }
            }
        } catch (_: IOException) {
        }
    }

    private companion object {
        const val BYTES_FED_BEFORE_CANCEL = 4L * 1024 * 1024
    }

    @Test
    fun localFile_ofContentWithANameLongerThanTheDiskAllows_keepsItsBytesAndExtension() = runTest {
        val name = "가".repeat(300) + ".pdf"
        val source = FileOperationSource.Content(TestMediaContentProvider.register("long", name, "pdf bytes".toByteArray()).toString(), name)

        val copy = SourceReader(context, archives).localFile(source)

        assertEquals("pdf bytes", copy.readText())
        assertEquals("pdf", copy.extension)
    }
}
