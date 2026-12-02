package com.doggy.clip_manager.feature.documentviewer.pdf

import android.graphics.Bitmap
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope

internal const val PAGE_CACHE_BYTES = 64L * 1024 * 1024
internal const val MAX_BASE_WIDTH_PX = 1600
internal const val MAX_BASE_PIXELS = 4L * 1024 * 1024
private const val SHARP_ENOUGH = 1.1f

internal class PageTile(val scale: Float, val region: PageRegion, val image: ImageBitmap)

internal data class PageGeometry(val leftPx: Float, val widthPx: Int)

private data class TileRequest(val page: Int, val pageWidthPx: Int, val region: PageRegion)

@Stable
internal class PdfPagesState(private val session: PdfSession, val info: PdfInfo, val list: LazyListState, scope: CoroutineScope) {
    private val sizes = mutableStateMapOf<Int, PageSize>()
    val bitmaps = PageCache<Bitmap>(PAGE_CACHE_BYTES) { it.allocationByteCount.toLong() }
    val tiles = mutableStateMapOf<Int, PageTile>()
    val zoom = PdfZoomState(list, scope)

    val currentPage: Int by derivedStateOf {
        val layout = list.layoutInfo
        val spans = layout.visibleItemsInfo.map { PageSpan(it.index, it.offset.toFloat(), (it.offset + it.size).toFloat()) }
        val start = layout.viewportStartOffset
        val transform = zoom.zoom
        dominantPage(spans, start + transform.toContentY(0f), start + transform.toContentY(zoom.viewport.height)) ?: 0
    }

    fun sizeOf(page: Int): PageSize = sizes[page] ?: info.firstPageSize

    fun tileTrigger(geometry: PageGeometry): Any = listOf(
        zoom.zoom,
        zoom.viewport,
        geometry,
        list.firstVisibleItemIndex,
        list.firstVisibleItemScrollOffset,
        list.layoutInfo.visibleItemsInfo.map { bitmaps[it.index]?.width },
    )

    suspend fun renderBase(page: Int, screenWidthPx: Int) {
        val size = sizes[page] ?: session.pageSize(page).also { sizes[page] = it }
        val widthPx = size.baseWidthPx(screenWidthPx)
        if (bitmaps[page]?.width == widthPx) return
        bitmaps.put(page, session.render(page, widthPx))
    }

    suspend fun refreshTiles(geometry: PageGeometry) {
        val transform = zoom.zoom
        val layout = list.layoutInfo
        val screenWidthPx = (geometry.widthPx * transform.scale).roundToInt()
        val requests = layout.visibleItemsInfo.mapNotNull { item ->
            val baseWidth = bitmaps[item.index]?.width ?: return@mapNotNull null
            if (screenWidthPx <= baseWidth * SHARP_ENOUGH) return@mapNotNull null
            val top = (item.offset - layout.viewportStartOffset).toFloat()
            val bounds = Rect(geometry.leftPx, top, geometry.leftPx + geometry.widthPx, top + item.size)
            visibleRegion(bounds, transform, zoom.viewport)?.let { TileRequest(item.index, screenWidthPx, it) }
        }
        val wanted = requests.mapTo(HashSet()) { it.page }
        tiles.keys.filter { it !in wanted || tiles[it]?.scale != transform.scale }.forEach { tiles.remove(it) }
        requests.forEach { request ->
            val rendered = session.render(request.page, request.pageWidthPx, request.region)
            tiles[request.page] = PageTile(transform.scale, request.region, rendered.asImageBitmap())
        }
    }

    suspend fun jumpTo(page: Int) {
        zoom.jumpTo(page)
    }
}

internal fun PageSize.baseWidthPx(screenWidthPx: Int): Int =
    min(screenWidthPx, sqrt(MAX_BASE_PIXELS * aspectRatio.toDouble()).toInt()).coerceAtLeast(1)
