package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

internal const val MIN_ZOOM = 1f
internal const val MAX_ZOOM = 4f
internal const val DOUBLE_TAP_ZOOM = 2.5f

internal data class Zoom(val scale: Float = MIN_ZOOM, val offset: Offset = Offset.Zero) {
    val isZoomed: Boolean get() = scale > MIN_ZOOM + 0.01f

    fun zoomedAt(focus: Offset, factor: Float, viewport: Size): Zoom {
        val target = (scale * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        return Zoom(target, focus - (focus - offset) * (target / scale)).clampedTo(viewport)
    }

    fun translatedBy(delta: Offset, viewport: Size): Zoom = copy(offset = offset + delta).clampedTo(viewport)

    fun clampedTo(viewport: Size): Zoom = copy(
        offset = Offset(
            offset.x.coerceIn(viewport.width * (MIN_ZOOM - scale), 0f),
            offset.y.coerceIn(viewport.height * (MIN_ZOOM - scale), 0f),
        ),
    )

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
