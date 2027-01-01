package com.doggy.clip_manager.feature.cleanup

import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.testing.repository.TestStoredFileRepository
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FULL_READ_OF_FINGERPRINT = 128 * 1024
private const val LARGEST_BUFFER = 1024 * 1024

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DuplicateScannerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val storedFiles = TestStoredFileRepository()
    private val events = mutableListOf<ScanEvent>()
    private val content = Random(7).nextBytes(FULL_READ_OF_FINGERPRINT * 3)

    private class HookedScanner(files: TestStoredFileRepository, private val hook: (File, InputStream) -> InputStream) : DuplicateScanner(files) {
        override fun read(file: File): InputStream = hook(file, super.read(file))
    }

    private fun list(file: File, sizeBytes: Long = file.length()): File = file.also { storedFiles.files += StoredFile(it, sizeBytes, 0L) }

    private fun write(name: String, bytes: ByteArray): File = File(folder.root, name).apply { writeBytes(bytes) }

    private fun file(name: String, bytes: ByteArray): File = list(write(name, bytes))

    private fun contentWithAnotherByteAt(index: Int): ByteArray = content.copyOf().also { it[index] = (it[index] + 1).toByte() }

    private suspend fun scan(scanner: DuplicateScanner = DuplicateScanner(storedFiles), minBytes: Long = 1L): List<Set<String>> {
        events.clear()
        scanner.scan(minBytes) { events += it }.getOrThrow()
        return events.filterIsInstance<ScanEvent.Found>().map { found -> found.copies.mapTo(HashSet()) { it.file.name } }
    }

    private val unreadable: Int get() = events.count { it == ScanEvent.Unreadable }

    @Test
    fun filesWithTheSameBytes_areFoundGroupByGroupLargestFirst() = runTest {
        file("small-1", byteArrayOf(1, 2))
        file("small-2", byteArrayOf(1, 2))
        file("small-other", byteArrayOf(2, 1))
        file("large-1", content)
        file("large-2", content)
        file("large-3", content)
        file("alone", content + 1)

        assertEquals(listOf(setOf("large-1", "large-2", "large-3"), setOf("small-1", "small-2")), scan())
        assertEquals(ScanEvent.Progress(1f), events.last())
    }

    @Test
    fun filesThatDifferInOneByteAnywhere_areNotDuplicates() = runTest {
        file("original", content)
        listOf(0, content.size / 2, content.size - 1).forEach { file("changed at $it", contentWithAnotherByteAt(it)) }

        assertEquals(emptyList<Set<String>>(), scan())
    }

    @Test
    fun filesWithTheSameEndsButTwoMiddles_makeOneGroupForEachMiddle() = runTest {
        val other = contentWithAnotherByteAt(content.size / 2)
        file("a1", content)
        file("b1", other)
        file("a2", content)
        file("b2", other)
        file("c", contentWithAnotherByteAt(content.size / 2 + 1))

        assertEquals(setOf(setOf("a1", "a2"), setOf("b1", "b2")), scan().toSet())
    }

    @Test
    fun oneFileUnderSeveralPaths_isNeverItsOwnDuplicate() = runTest {
        val original = file("original", content)
        list(original)
        list(original, sizeBytes = 5)
        list(Files.createLink(File(folder.root, "hard link").toPath(), original.toPath()).toFile())
        list(Files.createSymbolicLink(File(folder.root, "symlink").toPath(), original.toPath()).toFile())
        val linkedFolder = Files.createSymbolicLink(File(folder.root, "linked folder").toPath(), folder.root.toPath()).toFile()
        list(File(linkedFolder, "original"))

        assertEquals(emptyList<Set<String>>(), scan())

        file("copy", content)
        val group = scan().single()
        assertEquals(2, group.size)
        assertTrue("copy" in group && "symlink" !in group)
    }

    @Test
    fun pathsThatDifferOnlyInCase_areOneFileBecauseSharedStorageIgnoresCase() = runTest {
        file("Trip.mkv", content)
        file("trip.MKV", content)

        assertEquals(emptyList<Set<String>>(), scan())
    }

    @Test
    fun emptyFiles_areNeverListedEvenWhenTheIndexGivesThemASize() = runTest {
        file("empty-1", ByteArray(0))
        file("empty-2", ByteArray(0))
        list(write("emptied-1", ByteArray(0)), sizeBytes = 10)
        list(write("emptied-2", ByteArray(0)), sizeBytes = 10)

        assertEquals(emptyList<Set<String>>(), scan(minBytes = 0))
    }

    @Test
    fun filesWhoseIndexedSizeIsOutOfDate_areComparedByTheirRealSize() = runTest {
        list(write("grown", content + 1), sizeBytes = content.size.toLong())
        file("a", content)
        file("b", content)

        assertEquals(listOf(setOf("a", "b")), scan())
    }

    @Test
    fun smallFiles_areLeftOutBelowTheMinimum() = runTest {
        file("small-1", byteArrayOf(1, 2))
        file("small-2", byteArrayOf(1, 2))
        file("large-1", content)
        file("large-2", content)

        assertEquals(listOf(setOf("large-1", "large-2")), scan(minBytes = 3))
    }

    @Test
    fun unreadableFile_isSkippedAndCountedWhileItsCopiesAreStillFound() = runTest {
        listOf("a", "b", "c", "d").forEach { file(it, content) }
        val opened = HashMap<String, Int>()
        val scanner = HookedScanner(storedFiles) { file, input ->
            val times = opened.merge(file.name, 1, Int::plus)
            if (file.name == "b" || (file.name == "a" && times == 2)) {
                input.close()
                throw IOException("unreadable")
            }
            input
        }

        assertEquals(listOf(setOf("c", "d")), scan(scanner))
        assertEquals(2, unreadable)
    }

    @Test
    fun fileThatChangesWhileItIsCompared_isLeftOutAndTheOthersAreComparedAgain() = runTest {
        val changing = file("a", content)
        file("b", content)
        file("c", contentWithAnotherByteAt(content.size / 2))
        var opened = 0
        val scanner = HookedScanner(storedFiles) { file, input ->
            if (file == changing && ++opened == 3) {
                input.close()
                changing.writeBytes(contentWithAnotherByteAt(content.size / 2))
                changing.setLastModified(1_000_000_000_000L)
                changing.inputStream()
            } else {
                input
            }
        }

        assertEquals(emptyList<Set<String>>(), scan(scanner))
        assertEquals(1, unreadable)
    }

    @Test
    fun manyLargeCopies_areReadInSmallPiecesWithTwoFilesOpenAtMost() = runTest {
        val large = Random(1).nextBytes(LARGEST_BUFFER * 4)
        repeat(20) { file("copy $it", large) }
        val open = AtomicInteger()
        var mostOpen = 0
        var largestRead = 0
        val scanner = HookedScanner(storedFiles) { _, input ->
            mostOpen = maxOf(mostOpen, open.incrementAndGet())
            object : FilterInputStream(input) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    largestRead = maxOf(largestRead, length)
                    return super.read(buffer, offset, length)
                }

                override fun close() {
                    open.decrementAndGet()
                    super.close()
                }
            }
        }

        assertEquals(20, scan(scanner).single().size)
        assertTrue("read $largestRead bytes at once", largestRead <= LARGEST_BUFFER)
        assertEquals(2, mostOpen)
        assertEquals(0, open.get())
    }

    @Test
    fun cancelledScan_stopsReadingInTheMiddleOfAFile() = runBlocking {
        val large = ByteArray(LARGEST_BUFFER * 8)
        file("a", large)
        file("b", large)
        val reading = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val readAfterCancel = AtomicInteger()
        val scanner = HookedScanner(storedFiles) { _, input ->
            object : FilterInputStream(input) {
                private var total = 0

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    total += length
                    if (cancelled.count == 0L) readAfterCancel.incrementAndGet()
                    if (total > LARGEST_BUFFER) {
                        reading.countDown()
                        check(cancelled.await(10, TimeUnit.SECONDS)) { "never cancelled" }
                    }
                    return super.read(buffer, offset, length)
                }
            }
        }

        val scan = async(Dispatchers.Default) { scanner.scan(1L) { synchronized(events) { events += it } } }
        assertTrue(reading.await(10, TimeUnit.SECONDS))
        scan.cancel()
        cancelled.countDown()
        scan.cancelAndJoin()

        assertTrue(scan.isCancelled)
        assertTrue("read on ${readAfterCancel.get()} times", readAfterCancel.get() <= 2)
        assertEquals(emptyList<ScanEvent>(), events.filterIsInstance<ScanEvent.Found>())
    }

    @Test
    fun failedListing_isReportedAsAFailure() = runTest {
        storedFiles.failure = IOException("no index")

        assertSame(storedFiles.failure, DuplicateScanner(storedFiles).scan(1L) {}.exceptionOrNull())
    }
}
