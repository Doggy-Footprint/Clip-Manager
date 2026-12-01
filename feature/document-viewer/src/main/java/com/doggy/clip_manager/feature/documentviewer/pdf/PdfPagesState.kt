package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf

internal const val PAGE_CACHE_BYTES = 64L * 1024 * 1024
internal const val MAX_BASE_WIDTH_PX = 1600

@Stable
internal class PdfPagesState(private val session: PdfSession, val info: PdfInfo, val list: LazyListState) {
    private val sizes = mutableStateMapOf<Int, PageSize>()
    val bitmaps = PageCache<Bitmap>(PAGE_CACHE_BYTES) { it.allocationByteCount.toLong() }

    val currentPage: Int by derivedStateOf {
        val layout = list.layoutInfo
        val spans = layout.visibleItemsInfo.map { PageSpan(it.index, it.offset.toFloat(), (it.offset + it.size).toFloat()) }
        dominantPage(spans, layout.viewportStartOffset.toFloat(), layout.viewportEndOffset.toFloat()) ?: 0
    }

    fun sizeOf(page: Int): PageSize = sizes[page] ?: info.firstPageSize

    suspend fun renderBase(page: Int, widthPx: Int) {
        if (bitmaps[page]?.width == widthPx) return
        val rendered = session.render(page, widthPx)
        sizes[page] = rendered.size
        bitmaps.put(page, rendered.bitmap)
    }

    suspend fun jumpTo(page: Int) {
        list.scrollToItem(page)
    }
}
