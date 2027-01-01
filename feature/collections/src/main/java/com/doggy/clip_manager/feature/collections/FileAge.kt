package com.doggy.clip_manager.feature.collections

import androidx.annotation.StringRes
import java.util.Calendar

internal enum class FileAge(@StringRes val label: Int) {
    TODAY(R.string.feature_collections_today),
    YESTERDAY(R.string.feature_collections_yesterday),
    THIS_WEEK(R.string.feature_collections_this_week),
    EARLIER(R.string.feature_collections_earlier),
}

internal class FileAges(now: Calendar) {
    private val today = now.midnight()
    private val yesterday = today.changed { add(Calendar.DAY_OF_MONTH, -1) }
    private val week = today.changed { add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + DAYS_IN_WEEK) % DAYS_IN_WEEK)) }

    fun of(modifiedMillis: Long): FileAge = when {
        modifiedMillis >= today.timeInMillis -> FileAge.TODAY
        modifiedMillis >= yesterday.timeInMillis -> FileAge.YESTERDAY
        modifiedMillis >= week.timeInMillis -> FileAge.THIS_WEEK
        else -> FileAge.EARLIER
    }

    private companion object {
        const val DAYS_IN_WEEK = 7

        fun Calendar.changed(change: Calendar.() -> Unit): Calendar = (clone() as Calendar).apply(change)

        fun Calendar.midnight(): Calendar = changed {
            listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND).forEach { set(it, 0) }
        }
    }
}
