package com.doggy.clip_manager.feature.videoplayer

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToLong

internal const val SCRUB_MS_PER_PANE_WIDTH = 90_000L

internal enum class SwipeAxis { SCRUB, BRIGHTNESS, VOLUME }

internal sealed interface SwipeIntent {
    data class Brightness(val delta: Float) : SwipeIntent
    data class Volume(val delta: Float) : SwipeIntent
    data class Scrub(val deltaMs: Long) : SwipeIntent
}

internal class SwipeInterpreter(
    private val startX: Float,
    private val width: Float,
    private val height: Float,
    private val touchSlop: Float,
) {
    private class Lock(val axis: SwipeAxis, val originDx: Float, val originDy: Float)

    private var lock: Lock? = null

    fun drag(dx: Float, dy: Float): SwipeIntent? {
        val current = lock ?: lockAxis(dx, dy)?.also { lock = it } ?: return null
        val right = dx - current.originDx
        val up = current.originDy - dy
        return when (current.axis) {
            SwipeAxis.SCRUB -> SwipeIntent.Scrub((right / width * SCRUB_MS_PER_PANE_WIDTH).roundToLong())
            SwipeAxis.BRIGHTNESS -> SwipeIntent.Brightness(up / height)
            SwipeAxis.VOLUME -> SwipeIntent.Volume(up / height)
        }
    }

    private fun lockAxis(dx: Float, dy: Float): Lock? {
        if (width <= 0f || height <= 0f || hypot(dx, dy) <= touchSlop) return null
        val axis = when {
            abs(dx) > abs(dy) -> SwipeAxis.SCRUB
            startX < width / 2f -> SwipeAxis.BRIGHTNESS
            else -> SwipeAxis.VOLUME
        }
        return Lock(axis, dx, dy)
    }
}
