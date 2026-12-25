package com.doggy.clip_manager.feature.videoplayer

import kotlin.math.abs

internal data class SeekScale(val durationMs: Long, val trackWidthPx: Int) {
    fun distancePx(fromMs: Long, toMs: Long): Float =
        if (durationMs <= 0) Float.POSITIVE_INFINITY else abs(toMs - fromMs).toFloat() / durationMs * trackWidthPx
}

internal fun snapToBookmark(releasedMs: Long, bookmarksMs: List<Long>, scale: SeekScale, reachPx: Float): Long {
    val nearest = bookmarksMs.minByOrNull { abs(it - releasedMs) } ?: return releasedMs
    return if (scale.distancePx(releasedMs, nearest) <= reachPx) nearest else releasedMs
}
