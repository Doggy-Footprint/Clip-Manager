package com.doggy.clip_manager.feature.cbzreader

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.testing.util.MainDispatcherRule
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CbzLastPageTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val reader = CbzReaderRobot(composeTestRule)

    private fun smallStore() = CbzReadingStore(context.getSharedPreferences("cbz-last-page-test", Context.MODE_PRIVATE), 3)

    @Test
    fun store_remembersThePageAcrossInstances() {
        CbzReadingStore(context).savePage("/sdcard/a.cbz", 7)

        assertEquals(7, CbzReadingStore(context).lastPage("/sdcard/a.cbz"))
        assertNull(CbzReadingStore(context).lastPage("/sdcard/b.cbz"))
    }

    @Test
    fun store_evictsTheLeastRecentlyReadBookPastItsCapacity() {
        val store = smallStore()
        listOf("a", "b", "c").forEach { store.savePage(it, 1) }
        store.savePage("a", 2)
        store.savePage("d", 3)

        assertNull(store.lastPage("b"))
        assertEquals(listOf(2, 1, 3), listOf("a", "c", "d").map { store.lastPage(it) })
    }

    @Test
    fun store_keepsTheTwoHundredMostRecentBooks() {
        val store = CbzReadingStore(context)
        (0..CbzReadingStore.CAPACITY).forEach { store.savePage("/books/$it.cbz", it) }

        assertNull(store.lastPage("/books/0.cbz"))
        assertEquals(1, store.lastPage("/books/1.cbz"))
        assertEquals(CbzReadingStore.CAPACITY, store.lastPage("/books/${CbzReadingStore.CAPACITY}.cbz"))
    }

    @Test
    fun bookKey_isTheAbsolutePath_andAnArchivedBookIsKeyedInsideItsContainer() {
        val container = File("/sdcard/test/archives/all.zip")

        assertEquals("/sdcard/test/archives/comic.cbz", FileOperationSource.Local(File("/sdcard/test/archives/comic.cbz")).bookKey)
        assertNotEquals(
            FileOperationSource.Archived(container, "x/comic.cbz").bookKey,
            FileOperationSource.Archived(container, "y/comic.cbz").bookKey,
        )
    }

    private fun book(pages: Int): File {
        val png = ByteArrayOutputStream().also {
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        val file = File(tempFolder.root, "book.cbz")
        ZipOutputStream(file.outputStream()).use { zip ->
            repeat(pages) { zip.putNextEntry(ZipEntry("p$it.png")); zip.write(png); zip.closeEntry() }
        }
        return file
    }

    private fun showReopenable(file: File): () -> Unit {
        var session by mutableIntStateOf(0)
        reader.showContent {
            key(session) {
                val books = remember { CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context)) }
                CbzViewerScreen(source = FileOperationSource.Local(file), onClose = {}, books = books)
            }
        }
        return { session++ }
    }

    @Test
    fun reopeningABook_startsOnTheLastPageRead() {
        val reopen = showReopenable(book(3))
        reader.awaitBadge("1/3")
        reader.tapRight()
        reader.tapRight()
        reader.tapLeft()
        reader.assertBadge("2/3")

        reopen()
        composeTestRule.waitForIdle()
        reader.awaitBadge("2/3")
    }

    @Test
    fun aSavedPagePastTheEndOfAShorterBook_opensOnItsLastPage() {
        val file = book(2)
        CbzReadingStore(context).savePage(file.absolutePath, 9)

        showReopenable(file)
        reader.awaitBadge("2/2")
    }
}
