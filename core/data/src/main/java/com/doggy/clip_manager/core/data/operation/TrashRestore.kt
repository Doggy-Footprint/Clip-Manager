package com.doggy.clip_manager.core.data.operation

import java.io.File

private const val MAX_NAME_BYTES = 255
private const val LONGEST_EXTENSION = 16

data class RestoredItem(val file: File, val strayedTo: String?)

internal fun restoreName(name: String, destDir: File): String {
    if (!File(destDir, name).exists()) return name
    val dot = name.lastIndexOf('.').takeIf { it > 0 && name.length - it <= LONGEST_EXTENSION } ?: name.length
    val (base, ext) = name.take(dot) to name.drop(dot)
    return generateSequence(1) { it + 1 }
        .map { if (it == 1) "_restore$ext" else "_restore$it$ext" }
        .map { ending -> base.cutToBytes(MAX_NAME_BYTES - ending.toByteArray().size) + ending }
        .first { !File(destDir, it).exists() }
}

private fun String.cutToBytes(limit: Int): String =
    generateSequence(this) { it.dropLast(if (it.last().isLowSurrogate()) 2 else 1) }.first { it.isEmpty() || it.toByteArray().size <= limit }
