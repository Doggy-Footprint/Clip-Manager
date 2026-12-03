package com.doggy.clip_manager.core.operation

import android.content.Context
import android.text.format.DateUtils

private const val TIMESTAMP_FLAGS = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or
    DateUtils.FORMAT_NUMERIC_DATE or DateUtils.FORMAT_SHOW_TIME

fun formatTimestamp(context: Context, millis: Long): String = DateUtils.formatDateTime(context, millis, TIMESTAMP_FLAGS)
