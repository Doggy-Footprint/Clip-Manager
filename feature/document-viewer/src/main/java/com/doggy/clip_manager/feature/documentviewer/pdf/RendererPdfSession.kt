package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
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
        val first = if (opened.pageCount > 0) opened.openPage(0).use { PageSize(it.width, it.height) } else PageSize.LETTER
        PdfInfo(opened.pageCount, first)
    }

    override suspend fun render(page: Int, pageWidthPx: Int, region: PageRegion): RenderedPage = withContext(renderThread) {
        val opened = checkNotNull(renderer) { "PDF session is not open" }
        opened.openPage(page).use { pdfPage ->
            val size = PageSize(pdfPage.width, pdfPage.height)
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
            RenderedPage(bitmap, size)
        }
    }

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
