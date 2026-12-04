package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.max

internal const val FIT_WIDTH_ZOOM = 1f
internal const val MAX_ZOOM = 4f
internal const val DOUBLE_TAP_ZOOM = 2.5f

internal data class ZoomFrame(val viewport: Size, val minScale: Float)

internal fun fitPageScale(viewportHeight: Float, pageHeight: Float): Float =
    if (pageHeight > 0f) (viewportHeight / pageHeight).coerceAtMost(FIT_WIDTH_ZOOM) else FIT_WIDTH_ZOOM

internal data class Zoom(val scale: Float = FIT_WIDTH_ZOOM, val offset: Offset = Offset.Zero) {
    val fitsWidth: Boolean get() = abs(scale - FIT_WIDTH_ZOOM) <= 0.01f

    fun scaledAt(focus: Offset, factor: Float, frame: ZoomFrame): Zoom {
        val target = (scale * factor).coerceIn(frame.minScale, MAX_ZOOM)
        return Zoom(target, focus - (focus - offset) * (target / scale))
    }

    fun translatedBy(delta: Offset, frame: ZoomFrame): Zoom = copy(offset = offset + delta).clampedTo(frame)

    fun clampedTo(frame: ZoomFrame): Zoom {
        val scale = scale.coerceIn(frame.minScale, MAX_ZOOM)
        val (width, height) = frame.viewport
        val x = if (scale < FIT_WIDTH_ZOOM) width * (FIT_WIDTH_ZOOM - scale) / 2 else offset.x.coerceIn(width * (FIT_WIDTH_ZOOM - scale), 0f)
        val y = offset.y.coerceIn(height * (FIT_WIDTH_ZOOM - max(scale, FIT_WIDTH_ZOOM)), 0f)
        return Zoom(scale, Offset(x, y))
    }

    fun toScreen(content: Rect): Rect = Rect(
        left = content.left * scale + offset.x,
        top = content.top * scale + offset.y,
        right = content.right * scale + offset.x,
        bottom = content.bottom * scale + offset.y,
    )

    fun toContentY(screenY: Float): Float = (screenY - offset.y) / scale
}

internal fun visibleRegion(page: Rect, zoom: Zoom, viewport: Size): PageRegion? {
    val screen = zoom.toScreen(page)
    val visible = screen.intersect(Rect(Offset.Zero, viewport))
    if (visible.width <= 0f || visible.height <= 0f) return null
    return PageRegion(
        left = (visible.left - screen.left) / screen.width,
        top = (visible.top - screen.top) / screen.height,
        right = (visible.right - screen.left) / screen.width,
        bottom = (visible.bottom - screen.top) / screen.height,
    )
}
