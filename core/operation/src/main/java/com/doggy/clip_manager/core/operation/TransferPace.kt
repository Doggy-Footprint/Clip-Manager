package com.doggy.clip_manager.core.operation

import com.doggy.clip_manager.core.data.operation.TransferProgress

private const val WINDOW_MILLIS = 5_000L
private const val MIN_SPAN_MILLIS = 1_000L
private const val MILLIS_PER_SECOND = 1_000L

data class TransferPace(val bytesPerSecond: Long, val secondsLeft: Long?)

internal class PaceMeter {
    private class Sample(val atMillis: Long, val bytes: Long)

    private val samples = ArrayDeque<Sample>()

    fun paceAt(nowMillis: Long, progress: TransferProgress): TransferPace? {
        if (samples.isNotEmpty() && progress.bytesDone < samples.last().bytes) samples.clear()
        samples.addLast(Sample(nowMillis, progress.bytesDone))
        while (samples.size > 2 && nowMillis - samples.first().atMillis > WINDOW_MILLIS) samples.removeFirst()
        val oldest = samples.first()
        val span = nowMillis - oldest.atMillis
        val moved = progress.bytesDone - oldest.bytes
        if (span < MIN_SPAN_MILLIS || moved <= 0L) return null
        val perSecond = (moved * MILLIS_PER_SECOND / span).coerceAtLeast(1L)
        val left = progress.bytesTotal - progress.bytesDone
        return TransferPace(perSecond, if (left > 0L) (left + perSecond - 1) / perSecond else null)
    }
}
