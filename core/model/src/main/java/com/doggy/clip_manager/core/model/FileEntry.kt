package com.doggy.clip_manager.core.model

import java.io.File

data class ChildCount(val visible: Int, val hidden: Int)

data class FileEntry(
    val file: File,
    val isDirectory: Boolean,
    val isVideo: Boolean,
    val sizeBytes: Long = 0L,
    val modifiedMillis: Long? = null,
    val children: ChildCount? = null,
)
