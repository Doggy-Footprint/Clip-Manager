package com.doggy.clip_manager.feature.collections

import android.graphics.Bitmap
import android.graphics.Color
import com.doggy.clip_manager.core.data.operation.ArchiveRepository
import com.doggy.clip_manager.core.ui.ThumbnailLoader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ComicCoversTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val other = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    private val covers = ComicCovers(ArchiveRepository()).orElse(ThumbnailLoader { _, _ -> other })

    private fun page(color: Int, side: Int = 8): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun coverOf(file: File, sizePx: Int = 8): Bitmap? = runBlocking { covers.load(file, sizePx) }

    @Test
    fun cover_isTheFirstPageInReadingOrder() {
        val comic = zipOf(
            folder.newFile("book.cbz"),
            "__MACOSX/1/._1.png" to byteArrayOf(0),
            ".hidden.png" to page(Color.BLACK),
            "chapter 10/1.png" to page(Color.GREEN),
            "chapter 2/10.png" to page(Color.BLUE),
            "chapter 2/9.png" to page(Color.RED),
            "chapter 1/notes.txt" to byteArrayOf(0),
        )

        assertEquals(Color.RED, coverOf(comic)?.getPixel(0, 0))
    }

    @Test
    fun bigPage_isReadNoLargerThanNeeded() {
        val comic = zipOf(folder.newFile("big.cbz"), "1.png" to page(Color.RED, side = 1024))

        assertEquals(128, coverOf(comic, sizePx = 100)?.width)
    }

    @Test
    fun comicReplacedByAnother_getsTheNewCover() {
        val comic = zipOf(folder.newFile("book.cbz"), "1.png" to page(Color.RED)).apply { setLastModified(1_000) }
        assertEquals(Color.RED, coverOf(comic)?.getPixel(0, 0))

        zipOf(comic, "1.png" to page(Color.BLUE), "2.png" to page(Color.RED)).setLastModified(5_000)

        assertEquals(Color.BLUE, coverOf(comic)?.getPixel(0, 0))
    }

    @Test
    fun comicWithoutPages_hasNoCover() {
        assertNull(coverOf(zipOf(folder.newFile("empty.cbz"), "notes.txt" to byteArrayOf(0))))
        assertNull(coverOf(folder.newFile("broken.cbz").apply { writeText("not a zip") }))
    }

    @Test
    fun fileOfAnotherKind_keepsItsOwnThumbnail() {
        assertTrue(coverOf(folder.newFile("clip.mp4")) === other)
    }
}
