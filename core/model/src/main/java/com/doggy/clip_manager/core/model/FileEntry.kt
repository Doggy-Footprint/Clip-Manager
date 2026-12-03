package com.doggy.clip_manager.core.model

import java.io.File

data class ChildCount(val visible: Int, val hidden: Int) {
    fun shown(showHidden: Boolean): Int = if (showHidden) visible + hidden else visible
}

data class FileEntry(
    val file: File,
    val isDirectory: Boolean,
    val isVideo: Boolean,
    val sizeBytes: Long = 0L,
    val modifiedMillis: Long? = null,
    val children: ChildCount? = null,
)
