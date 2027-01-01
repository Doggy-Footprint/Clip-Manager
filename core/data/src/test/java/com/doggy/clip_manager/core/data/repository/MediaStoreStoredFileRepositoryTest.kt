package com.doggy.clip_manager.core.data.repository

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.CursorWrapper
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.CancellationSignal
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.model.StoredFile
import com.doggy.clip_manager.core.model.StoredFileOrder.LARGEST
import com.doggy.clip_manager.core.model.StoredFileOrder.NEWEST
import com.doggy.clip_manager.core.model.StoredFileQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaStoreStoredFileRepositoryTest {

    class FileIndex : ContentProvider() {
        private val table = SQLiteDatabase.create(null).apply {
            execSQL("CREATE TABLE files (_id INTEGER PRIMARY KEY, _data TEXT, _size INTEGER, date_modified INTEGER)")
        }
        var rowsRead = 0
        var answer: (CancellationSignal?, () -> Cursor) -> Cursor? = { _, read -> read() }

        fun add(path: String?, size: Long?, modifiedSeconds: Long) {
            table.execSQL("INSERT INTO files (_data, _size, date_modified) VALUES (?, ?, ?)", arrayOf(path, size, modifiedSeconds))
        }

        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor? =
            query(uri, projection, selection, args, order, null)

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            args: Array<out String>?,
            order: String?,
            signal: CancellationSignal?,
        ): Cursor? {
            check(uri == MediaStore.Files.getContentUri("external")) { "$uri does not cover every storage volume" }
            return answer(signal) {
                object : CursorWrapper(table.query("files", projection, selection, args, null, null, order)) {
                    override fun moveToNext(): Boolean = super.moveToNext().also { if (it) rowsRead++ }
                }
            }
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
    }

    @get:Rule
    val storage = TemporaryFolder()

    private lateinit var index: FileIndex
    private val repository = MediaStoreStoredFileRepository(ApplicationProvider.getApplicationContext<Context>())

    @Before
    fun installFileIndex() {
        index = Robolectric.buildContentProvider(FileIndex::class.java)
            .create(ProviderInfo().apply { authority = MediaStore.AUTHORITY })
            .get()
    }

    private fun stored(path: String, size: Long? = 1L, modifiedSeconds: Long = 1L): File {
        val file = File(storage.root, path)
        file.parentFile?.mkdirs()
        file.createNewFile()
        index.add(file.path, size, modifiedSeconds)
        return file
    }

    private suspend fun namesOf(query: StoredFileQuery): List<String> = repository.find(query).getOrThrow().map { it.file.name }

    @Test
    fun find_listsFilesWithTheirSizeAndTimeInTheOrderAskedFor() = runTest {
        val old = stored("internal/old.mkv", size = 5_000_000_000L, modifiedSeconds = 10)
        val recent = stored("card/recent.txt", size = 7, modifiedSeconds = 30)
        val unsized = stored("internal/unsized.bin", size = null, modifiedSeconds = 20)

        val files = listOf(
            StoredFile(recent, 7L, 30_000L),
            StoredFile(unsized, 0L, 20_000L),
            StoredFile(old, 5_000_000_000L, 10_000L),
        )
        assertEquals(files, repository.find(StoredFileQuery(NEWEST)).getOrThrow())
        assertEquals(files.sortedByDescending { it.sizeBytes }, repository.find(StoredFileQuery(LARGEST)).getOrThrow())
    }

    @Test
    fun find_leavesOutFoldersMissingFilesAndTheTrashOfEveryVolume() = runTest {
        stored("internal/kept.txt")
        stored("internal/.clip_trash/3f2a")
        stored("card/.clip_trash/folder/inner.txt")
        stored("card/my.clip_trash/also-kept.txt")
        stored("card/.clipxtrash/third-kept.txt")
        index.add(storage.newFolder("folder").path, 4096, 9)
        index.add(File(storage.root, "gone.txt").path, 1, 9)
        index.add(null, 1, 9)

        assertEquals(setOf("kept.txt", "also-kept.txt", "third-kept.txt"), namesOf(StoredFileQuery(NEWEST)).toSet())
    }

    @Test
    fun find_matchesWholeExtensionsInAnyCase() = runTest {
        listOf("a.cbz", "b.CBZ", "c.Pdf", "d.xcbz", "cbz", "e.cbz.txt").forEach { stored(it) }

        assertEquals(setOf("a.cbz", "b.CBZ", "c.Pdf"), namesOf(StoredFileQuery(NEWEST, extensions = setOf("cbz", "PDF"))).toSet())
    }

    @Test
    fun find_keepsToTheFolderAskedForEvenWhenItsNameHoldsWildcards() = runTest {
        stored("Down_50%/in.txt")
        stored("Down_50%/deep/inner.txt")
        stored("Down_50%load/sibling.txt")
        stored("Downx50zz/lookalike.txt")

        assertEquals(setOf("in.txt", "inner.txt"), namesOf(StoredFileQuery(NEWEST, under = File(storage.root, "Down_50%"))).toSet())
    }

    @Test
    fun find_leavesOutFilesBelowTheMinimumSize() = runTest {
        stored("small.bin", size = 99)
        stored("exact.bin", size = 100)
        stored("unsized.bin", size = null)
        stored("large.bin", size = 1_000)

        assertEquals(listOf("large.bin", "exact.bin"), namesOf(StoredFileQuery(LARGEST, minBytes = 100)))
    }

    @Test
    fun find_withALimit_countsOnlyKeptFilesAndStopsReadingThere() = runTest {
        index.add(File(storage.root, "gone.txt").path, 1, 1_000)
        repeat(50) { stored("$it.txt", modifiedSeconds = it.toLong()) }

        assertEquals(listOf("49.txt", "48.txt"), namesOf(StoredFileQuery(NEWEST, limit = 2)))
        assertEquals(3, index.rowsRead)
    }

    @Test
    fun find_reportsAnUnansweredOrRefusedQueryAsAFailureAndAnEmptyStorageAsNoFiles() = runTest {
        assertEquals(emptyList<StoredFile>(), repository.find(StoredFileQuery(NEWEST)).getOrThrow())

        index.answer = { _, _ -> null }
        assertTrue(repository.find(StoredFileQuery(NEWEST)).isFailure)

        index.answer = { _, _ -> throw SecurityException("no storage permission") }
        assertTrue(repository.find(StoredFileQuery(NEWEST)).exceptionOrNull() is SecurityException)
    }

    @Test
    fun find_whenCancelled_stopsTheRunningQueryAndReportsNoResult() = runBlocking {
        val started = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        index.answer = { signal, read ->
            signal?.setOnCancelListener { stopped.countDown() }
            started.countDown()
            check(stopped.await(10, TimeUnit.SECONDS)) { "the query was never told to stop" }
            signal?.throwIfCanceled()
            read()
        }

        val search = async(Dispatchers.Default) { repository.find(StoredFileQuery(NEWEST)) }
        assertTrue(started.await(10, TimeUnit.SECONDS))
        search.cancelAndJoin()

        assertEquals(0L, stopped.count)
        assertTrue(search.isCancelled)
    }
}
