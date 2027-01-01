package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.model.FileEntry

internal fun List<FileEntry>.rangeBetween(start: Int, pressed: FileEntry): List<FileEntry> {
    val end = indexOfFirst { it.file == pressed.file }
    if (start < 0 || end < 0) return listOf(pressed)
    return subList(minOf(start, end), maxOf(start, end) + 1)
}
