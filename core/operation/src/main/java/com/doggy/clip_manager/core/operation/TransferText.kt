package com.doggy.clip_manager.core.operation

import android.content.res.Resources
import com.doggy.clip_manager.core.data.operation.TransferProgress

internal const val SEPARATOR = " · "
private const val FULL_PERCENT = 100
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L

internal fun TransferProgress.fraction(): Float? = when {
    bytesTotal > 0L -> (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f)
    filesTotal > 0 -> (filesDone.toFloat() / filesTotal).coerceIn(0f, 1f)
    else -> null
}

internal fun TransferProgress.percent(): Int? = fraction()?.let { (it * FULL_PERCENT).toInt() }

internal fun Resources.timeLeft(seconds: Long): String {
    if (seconds < SECONDS_PER_MINUTE) return getString(R.string.core_operation_seconds_left, seconds)
    val minutes = (seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE
    if (minutes < MINUTES_PER_HOUR) return getString(R.string.core_operation_minutes_left, minutes)
    return getString(R.string.core_operation_hours_left, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}
