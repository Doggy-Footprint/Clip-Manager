package com.doggy.clip_manager.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ZoomTransform(val scale: Float, val offset: Offset) {
    companion object {
        val Identity = ZoomTransform(1f, Offset.Zero)
    }
}

data class ZoomFrame(val viewport: Size, val content: Size, val maxScale: Float) {

    val fitted: Size = if (viewport.width <= 0f || viewport.height <= 0f || content.width <= 0f || content.height <= 0f) {
        viewport
    } else {
        val fit = min(viewport.width / content.width, viewport.height / content.height)
        Size(content.width * fit, content.height * fit)
    }

    private val center = Offset(viewport.width / 2f, viewport.height / 2f)

    fun room(scale: Float): Offset = Offset(
        max(0f, (fitted.width * scale - viewport.width) / 2f),
        max(0f, (fitted.height * scale - viewport.height) / 2f),
    )

    fun clamp(transform: ZoomTransform): ZoomTransform {
        val scale = transform.scale.coerceIn(1f, maxScale)
        val room = room(scale)
        return ZoomTransform(
            scale,
            Offset(transform.offset.x.coerceIn(-room.x, room.x), transform.offset.y.coerceIn(-room.y, room.y)),
        )
    }

    fun gesture(transform: ZoomTransform, centroid: Offset, pan: Offset, zoom: Float): ZoomTransform {
        val scale = (transform.scale * zoom).coerceIn(1f, maxScale)
        val anchor = (centroid - center - transform.offset) / transform.scale
        return clamp(ZoomTransform(scale, centroid + pan - center - anchor * scale))
    }

    fun doubleTap(transform: ZoomTransform, tap: Offset, scale: Float): ZoomTransform =
        if (transform.scale > 1f) ZoomTransform.Identity else gesture(ZoomTransform.Identity, tap, Offset.Zero, scale)

    fun consumesDrag(transform: ZoomTransform, drag: Offset): Boolean {
        if (transform.scale <= 1f) return false
        if (abs(drag.y) >= abs(drag.x)) return true
        val room = room(transform.scale).x
        return if (drag.x > 0f) transform.offset.x < room - EDGE_SLACK_PX else transform.offset.x > -room + EDGE_SLACK_PX
    }

    fun visibleContent(transform: ZoomTransform): Rect {
        if (fitted.width <= 0f || fitted.height <= 0f) return FULL
        val left = center.x - fitted.width / 2f
        val top = center.y - fitted.height / 2f
        fun toContent(screen: Offset): Offset {
            val layout = center + (screen - center - transform.offset) / transform.scale
            return Offset(((layout.x - left) / fitted.width).coerceIn(0f, 1f), ((layout.y - top) / fitted.height).coerceIn(0f, 1f))
        }
        return Rect(toContent(Offset.Zero), toContent(Offset(viewport.width, viewport.height)))
    }

    private companion object {
        const val EDGE_SLACK_PX = 0.5f
        val FULL = Rect(0f, 0f, 1f, 1f)
    }
}
