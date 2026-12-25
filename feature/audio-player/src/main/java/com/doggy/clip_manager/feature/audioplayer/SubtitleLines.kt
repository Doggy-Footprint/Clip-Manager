package com.doggy.clip_manager.feature.audioplayer

private const val MAX_LINES = 20_000
private const val MAX_LINE_LENGTH = 1_000
private const val CUE_ARROW = "-->"

private val CUE_START = Regex("""^\s*(?:(\d{1,4}):)?(\d{1,2}):(\d{1,2})(?:[.,](\d{1,3}))?\s*-->""")
private val LYRIC_TIMES = Regex("""^(?:\s*\[(?:\d{1,2}:)?\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\])+""")
private val LYRIC_TIME = Regex("""\[(?:(\d{1,2}):(?=\d{1,3}:\d{1,2}\.))?(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]""")
private val LYRIC_OFFSET = Regex("""^\s*\[offset:\s*([+-]?\d{1,9})\s*\]""", RegexOption.IGNORE_CASE)
private val MARKUP = Regex("""<[^<>]*>|\{\\[^{}]*\}""")
private val ENTITIES = listOf("&lt;" to "<", "&gt;" to ">", "&nbsp;" to " ", "&lrm;" to "", "&rlm;" to "", "&amp;" to "&")

internal data class SubtitleLine(val startMs: Long, val text: String)

internal fun parseSubtitle(text: String): List<SubtitleLine> {
    val lines = text.lineSequence().map { it.take(MAX_LINE_LENGTH) }
    val timed = if (CUE_ARROW in text) cues(lines) else lyrics(lines)
    return timed.take(MAX_LINES).toList()
        .groupBy({ it.startMs }, { it.text })
        .map { (startMs, texts) -> SubtitleLine(startMs, texts.distinct().joinToString("\n").take(MAX_LINE_LENGTH)) }
        .sortedBy { it.startMs }
}

internal fun List<SubtitleLine>.indexAt(positionMs: Long): Int {
    val found = binarySearchBy(positionMs) { it.startMs }
    return if (found >= 0) found else -found - 2
}

private fun cues(lines: Sequence<String>): Sequence<SubtitleLine> = sequence {
    var startMs: Long? = null
    val said = mutableListOf<String>()
    suspend fun SequenceScope<SubtitleLine>.close() {
        val text = said.joinToString("\n") { it.plain() }.trim()
        startMs?.let { if (text.isNotEmpty()) yield(SubtitleLine(it, text)) }
        said.clear()
        startMs = null
    }
    for (line in lines) {
        val start = CUE_START.find(line)
        when {
            start != null -> {
                if (said.size > 1 && said.last().isCueNumber()) said.removeAt(said.lastIndex)
                close()
                startMs = start.timeMs()
            }
            line.isBlank() -> close()
            startMs != null -> said += line
        }
    }
    close()
}

private fun lyrics(lines: Sequence<String>): Sequence<SubtitleLine> = sequence {
    var offsetMs = 0L
    for (line in lines) {
        LYRIC_OFFSET.find(line)?.let { offsetMs = it.groupValues[1].toLong() }
        val times = LYRIC_TIMES.find(line)?.value ?: continue
        val text = line.removePrefix(times).plain().trim()
        if (text.isEmpty()) continue
        for (time in LYRIC_TIME.findAll(times)) yield(SubtitleLine((time.timeMs() - offsetMs).coerceAtLeast(0L), text))
    }
}

private fun MatchResult.timeMs(): Long {
    val (hours, minutes, seconds, fraction) = destructured
    val wholeSeconds = ((hours.toLongOrNull() ?: 0L) * 60 + minutes.toLong()) * 60 + seconds.toLong()
    return wholeSeconds * 1_000 + fraction.padEnd(3, '0').toLong()
}

private fun String.isCueNumber() = isNotBlank() && trim().all { it in '0'..'9' }

private fun String.plain() = ENTITIES.fold(replace(MARKUP, "")) { text, (entity, character) -> text.replace(entity, character) }
