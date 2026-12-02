package com.doggy.clip_manager.feature.cbzreader

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.data.operation.SourceReader
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CbzPagesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun comic(vararg paths: String): File {
        val page = png(8, 8)
        val file = File(tempFolder.root, "book.cbz")
        ZipOutputStream(file.outputStream()).use { zip ->
            paths.forEach { path ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(page)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun pagesOf(file: File): List<String> = runBlocking {
        val books = CbzBooks(SourceReader(context, ArchiveRepository()), ArchiveRepository(), CbzReadingStore(context))
        (books.open(FileOperationSource.Local(file), null) as CbzContent.Pages).entries
    }

    @Test
    fun pagesNumberedWithoutLeadingZeros_readInNumberOrder() {
        assertEquals(listOf("1.png", "2.png", "10.png"), pagesOf(comic("10.png", "2.png", "1.png")))
    }

    @Test
    fun pagesInsideFolders_readFolderByFolder_andSkipHiddenFiles() {
        val book = comic("Vol 10/1.png", "Vol 2/1.png", "Vol 1/2.png", "Vol 1/1.png", "__MACOSX/Vol 1/._1.png", "Vol 1/._2.png")

        assertEquals(listOf("Vol 1/1.png", "Vol 1/2.png", "Vol 2/1.png", "Vol 10/1.png"), pagesOf(book))
    }

    @Test
    fun aPageTooBigToDraw_decodesUnderTheDrawLimit_atNoLessThanHalfItsWidth() {
        val page = requireNotNull(decodePage(png(SCAN_SIDE_PX, SCAN_SIDE_PX), maxSidePx = null))

        assertTrue("${page.width}x${page.height}", page.allocationByteCount <= DRAW_LIMIT_BYTES)
        assertTrue("${page.width}x${page.height}", page.width >= SCAN_SIDE_PX / 2)
    }

    private companion object {
        const val SCAN_SIDE_PX = 5200
        const val DRAW_LIMIT_BYTES = 100 * 1024 * 1024
    }
}
