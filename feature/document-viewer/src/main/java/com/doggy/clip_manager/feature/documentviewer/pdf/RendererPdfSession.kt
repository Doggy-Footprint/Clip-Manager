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
        PdfInfo(opened.pageCount, if (opened.pageCount > 0) opened.sizeOf(0) else PageSize.LETTER)
    }

    override suspend fun pageSize(page: Int): PageSize = withContext(renderThread) { opened().sizeOf(page) }

    override suspend fun render(page: Int, pageWidthPx: Int, region: PageRegion): Bitmap = withContext(renderThread) {
        opened().openReadable(page).use { pdfPage ->
            val size = pdfPage.size(page)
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

    private fun PdfEngine.sizeOf(page: Int): PageSize = openReadable(page).use { it.size(page) }

    private fun PdfEngine.openReadable(page: Int): PdfEnginePage = try {
        openPage(page)
    } catch (e: IllegalStateException) {
        throw IOException("page ${page + 1} cannot be loaded", e)
    }

    private fun PdfEnginePage.size(page: Int): PageSize =
        if (width > 0 && height > 0) PageSize(width, height) else throw IOException("page ${page + 1} has no size")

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
