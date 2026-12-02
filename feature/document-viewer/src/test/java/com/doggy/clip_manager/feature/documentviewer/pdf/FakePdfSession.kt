package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import java.io.IOException
import kotlin.math.roundToInt

internal data class RenderCall(val page: Int, val pageWidthPx: Int, val region: PageRegion)

internal class FakePdfSession(
    private val pages: List<PageSize>,
    private val openFailure: Exception? = null,
    private val unreadablePages: Set<Int> = emptySet(),
) : PdfSession {
    var closeCount = 0
        private set
    val renders = mutableListOf<RenderCall>()

    override suspend fun open(): PdfInfo {
        openFailure?.let { throw it }
        return PdfInfo(pages.size, pages.first())
    }

    override suspend fun pageSize(page: Int): PageSize {
        if (page in unreadablePages) throw IOException("cannot load page")
        return pages[page]
    }

    override suspend fun render(page: Int, pageWidthPx: Int, region: PageRegion): Bitmap {
        if (page in unreadablePages) throw IOException("cannot load page")
        renders += RenderCall(page, pageWidthPx, region)
        val size = pages[page]
        val width = (pageWidthPx * region.width).roundToInt().coerceAtLeast(1)
        val height = (pageWidthPx / size.aspectRatio * region.height).roundToInt().coerceAtLeast(1)
        check(width.toLong() * height * BYTES_PER_PIXEL <= PLATFORM_DRAW_LIMIT_BYTES) { "Canvas: trying to draw too large(${width}x$height) bitmap." }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    }

    override suspend fun close() {
        closeCount++
    }
}

private const val BYTES_PER_PIXEL = 4
private const val PLATFORM_DRAW_LIMIT_BYTES = 100L * 1024 * 1024
