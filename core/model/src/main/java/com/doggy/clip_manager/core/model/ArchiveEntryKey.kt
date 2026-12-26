package com.doggy.clip_manager.core.model

fun archiveEntryKey(crc: Long, size: Long): String =
    "archive-entry:${(crc and 0xFFFFFFFFL).toString(16).padStart(8, '0')}:$size"

fun isArchiveEntryKeyOf(key: String, size: Long): Boolean = key.startsWith("archive-entry:") && key.endsWith(":$size")
