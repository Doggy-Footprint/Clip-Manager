package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class RendererPdfSession(
    private val file: File,
    private val openEngine: (ParcelFileDescriptor) -> PdfEngine = ::FrameworkPdfEngine,
) : PdfSession {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val renderThread = Dispatchers.IO.limitedParallelism(1)

    @Volatile
    private var descriptor: ParcelFileDescriptor? = null

    @Volatile
    private var engine: PdfEngine? = null

    @Volatile
    private var closed = false

    override suspend fun open(): PdfInfo = withContext(renderThread) {
        check(!closed && descriptor == null) { "PDF session opens once" }
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor = fd
        val opened = openEngine(fd)
        engine = opened
        PdfInfo(opened.pageCount, opened.placeholderSize())
    }

    override suspend fun pageSize(page: Int): PageSize = withContext(renderThread) {
        opened().readPage(page) { _, size -> size }
    }

    override suspend fun render(page: Int, pageWidthPx: Int, region: PageRegion): Bitmap = withContext(renderThread) {
        opened().readPage(page) { pdfPage, size ->
            val pageHeightPx = pageWidthPx / size.aspectRatio
            val bitmap = Bitmap.createBitmap(
                (region.width * pageWidthPx).roundToInt().coerceAtLeast(1),
                (region.height * pageHeightPx).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(Color.WHITE)
            val transform = Matrix().apply {
                setScale(pageWidthPx / size.width.toFloat(), pageHeightPx / size.height)
                postTranslate(-region.left * pageWidthPx, -region.top * pageHeightPx)
            }
            pdfPage.render(bitmap, transform)
            bitmap
        }
    }

    private fun opened(): PdfEngine = checkNotNull(engine) { "PDF session is not open" }

    private fun PdfEngine.placeholderSize(): PageSize = try {
        if (pageCount > 0) readPage(0) { _, size -> size } else PageSize.LETTER
    } catch (e: IOException) {
        PageSize.LETTER
    }

    private fun <T> PdfEngine.readPage(page: Int, read: (PdfEnginePage, PageSize) -> T): T = try {
        openPage(page).use { pdfPage ->
            val size = PageSize(pdfPage.width, pdfPage.height)
            if (size.width <= 0 || size.height <= 0) throw IOException("page ${page + 1} has no size")
            read(pdfPage, size)
        }
    } catch (e: RuntimeException) {
        throw IOException("page ${page + 1} cannot be read", e)
    }

    override suspend fun close() {
        withContext(NonCancellable + renderThread) {
            if (!closed) {
                closed = true
                engine?.close()
                descriptor?.close()
                engine = null
                descriptor = null
            }
        }
    }
}
