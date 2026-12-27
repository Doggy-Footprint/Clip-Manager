package com.doggy.clip_manager.feature.videoplayer

internal data class TimelineFile(val path: String, val durationMs: Long, val fingerprint: String? = null)

internal data class FilePosition(val file: Int, val positionMs: Long)

internal data class Timeline(val files: List<TimelineFile> = emptyList()) {
    private val starts = files.runningFold(0L) { end, file -> end + file.durationMs }

    val durationMs: Long get() = starts.last()

    fun startOf(file: Int): Long = starts[file]

    fun groupPosition(at: FilePosition): Long {
        val longest = if (at.file < files.lastIndex) files[at.file].durationMs else Long.MAX_VALUE
        return starts[at.file] + at.positionMs.coerceIn(0L, longest)
    }

    fun locate(positionMs: Long): FilePosition {
        val position = maxOf(positionMs, 0L)
        val file = files.indices.lastOrNull { starts[it] <= position && files[it].durationMs > 0 } ?: 0
        return FilePosition(file, position - starts[file])
    }

    fun rangeWithin(file: Int, startMs: Long, endMs: Long): LongRange? {
        val start = maxOf(startMs, starts[file]) - starts[file]
        val end = minOf(endMs, starts[file + 1]) - starts[file]
        return if (end > start) start..end else null
    }

    fun hasSameSpansAs(other: Timeline): Boolean =
        files.map { it.fingerprint to it.durationMs } == other.files.map { it.fingerprint to it.durationMs }
}
