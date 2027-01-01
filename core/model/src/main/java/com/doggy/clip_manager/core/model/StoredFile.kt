package com.doggy.clip_manager.core.model

import java.io.File

data class StoredFile(val file: File, val sizeBytes: Long, val modifiedMillis: Long)

enum class StoredFileOrder { NEWEST, LARGEST }

data class StoredFileQuery(
    val order: StoredFileOrder,
    val extensions: Set<String> = emptySet(),
    val under: File? = null,
    val minBytes: Long = 0L,
    val limit: Int? = null,
)
