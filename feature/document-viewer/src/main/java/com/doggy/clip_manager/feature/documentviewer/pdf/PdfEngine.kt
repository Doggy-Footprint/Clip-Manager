package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor

internal interface PdfEngine : AutoCloseable {
    val pageCount: Int

    fun openPage(index: Int): PdfEnginePage
}

internal interface PdfEnginePage : AutoCloseable {
    val width: Int
    val height: Int

    fun render(destination: Bitmap, transform: Matrix)
}

internal class FrameworkPdfEngine(descriptor: ParcelFileDescriptor) : PdfEngine {
    private val renderer = PdfRenderer(descriptor)

    override val pageCount: Int get() = renderer.pageCount

    override fun openPage(index: Int): PdfEnginePage = FrameworkPdfPage(renderer.openPage(index))

    override fun close() = renderer.close()
}

private class FrameworkPdfPage(private val page: PdfRenderer.Page) : PdfEnginePage {
    override val width: Int get() = page.width
    override val height: Int get() = page.height

    override fun render(destination: Bitmap, transform: Matrix) =
        page.render(destination, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

    override fun close() = page.close()
}
