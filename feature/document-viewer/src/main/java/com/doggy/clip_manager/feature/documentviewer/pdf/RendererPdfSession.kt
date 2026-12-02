package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class RendererPdfSession(private val file: File) : PdfSession {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val renderThread = Dispatchers.IO.limitedParallelism(1)

    @Volatile
    private var descriptor: ParcelFileDescriptor? = null

    @Volatile
    private var renderer: PdfRenderer? = null

    @Volatile
    private var closed = false

    override suspend fun open(): PdfInfo = withContext(renderThread) {
        check(!closed && descriptor == null) { "PDF session opens once" }
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor = fd
        val opened = PdfRenderer(fd)
        renderer = opened
        PdfInfo(opened.pageCount, if (opened.pageCount > 0) opened.sizeOf(0) else PageSize.LETTER)
    }

    override suspend fun pageSize(page: Int): PageSize = withContext(renderThread) { opened().sizeOf(page) }

    override suspend fun render(page: Int, pageWidthPx: Int, region: PageRegion): Bitmap = withContext(renderThread) {
        opened().openReadable(page).use { pdfPage ->
            val size = pdfPage.size()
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
            pdfPage.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    private fun opened(): PdfRenderer = checkNotNull(renderer) { "PDF session is not open" }

    private fun PdfRenderer.sizeOf(page: Int): PageSize = openReadable(page).use { it.size() }

    private fun PdfRenderer.openReadable(page: Int): PdfRenderer.Page = try {
        openPage(page)
    } catch (e: IllegalStateException) {
        throw IOException("page ${page + 1} cannot be loaded", e)
    }

    private fun PdfRenderer.Page.size(): PageSize =
        if (width > 0 && height > 0) PageSize(width, height) else throw IOException("page ${index + 1} has no size")

    override suspend fun close() {
        withContext(NonCancellable + renderThread) {
            if (!closed) {
                closed = true
                renderer?.close()
                descriptor?.close()
                renderer = null
                descriptor = null
            }
        }
    }
}
