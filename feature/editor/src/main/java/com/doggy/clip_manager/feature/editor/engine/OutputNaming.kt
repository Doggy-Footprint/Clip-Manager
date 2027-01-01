package com.doggy.clip_manager.feature.editor.engine

import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val LONGEST_NAME_BYTES = 255

object OutputNaming {

    private val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun outputFileFor(
        input: File,
        extension: String,
        nowMillis: Long,
        zone: ZoneId,
        exists: (File) -> Boolean,
    ): File {
        val name = input.name
        val lastDot = name.lastIndexOf('.')
        val base = if (lastDot > 0) name.substring(0, lastDot) else name
        val timestamp = TIMESTAMP_FORMAT.format(Instant.ofEpochMilli(nowMillis).atZone(zone))
        val parent = input.parentFile

        var suffix = ""
        var counter = 1
        while (true) {
            val candidate = File(parent, fittingName(base, "_edit_$timestamp$suffix.$extension"))
            if (!exists(candidate)) return candidate
            suffix = "_$counter"
            counter++
        }
    }

    private fun fittingName(base: String, ending: String): String {
        var kept = base
        while (bytesOf(kept) + bytesOf(ending) > LONGEST_NAME_BYTES) kept = kept.substring(0, kept.offsetByCodePoints(kept.length, -1))
        return kept + ending
    }

    private fun bytesOf(text: String): Int = text.toByteArray(Charsets.UTF_8).size
}
