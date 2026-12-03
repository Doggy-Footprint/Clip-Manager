package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap

internal data class PageSize(val width: Int, val height: Int) {
    val aspectRatio: Float get() = width.toFloat() / height

    companion object {
        val LETTER = PageSize(612, 792)
    }
}

internal data class PageRegion(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val FULL = PageRegion(0f, 0f, 1f, 1f)
    }
}

internal data class PdfInfo(val pageCount: Int, val firstPageSize: PageSize)

internal data class RenderedPage(val bitmap: Bitmap, val size: PageSize)

internal interface PdfSession {
    suspend fun open(): PdfInfo

    suspend fun render(page: Int, pageWidthPx: Int, region: PageRegion = PageRegion.FULL): RenderedPage

    suspend fun close()
}
