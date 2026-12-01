package com.doggy.clip_manager.feature.documentviewer.text

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal const val MAX_MATCHES = 10_000

internal data class TextMatch(val line: Int, val start: Int, val end: Int)

internal data class TextMatches(val matches: List<TextMatch>, val truncated: Boolean) {
    companion object {
        val NONE = TextMatches(emptyList(), truncated = false)
    }
}

internal fun findInLine(text: String, line: Int, query: String, into: MutableList<TextMatch>, limit: Int) {
    var from = 0
    while (into.size < limit) {
        val at = text.indexOf(query, from, ignoreCase = true)
        if (at < 0) return
        into += TextMatch(line, at, at + query.length)
        from = at + query.length
    }
}

internal fun findInLines(lines: List<String>, query: String, limit: Int = MAX_MATCHES): TextMatches {
    val found = ArrayList<TextMatch>()
    lines.forEachIndexed { line, text -> findInLine(text, line, query, found, limit) }
    return TextMatches(found, truncated = found.size >= limit)
}

private fun List<TextMatch>.firstIndexOnOrAfter(line: Int): Int {
    var low = 0
    var high = size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (this[mid].line < line) low = mid + 1 else high = mid
    }
    return low
}

internal fun List<TextMatch>.onLine(line: Int): List<TextMatch> {
    val first = firstIndexOnOrAfter(line)
    var end = first
    while (end < size && this[end].line == line) end++
    return subList(first, end)
}

internal fun List<TextMatch>.nearestFrom(line: Int): Int = firstIndexOnOrAfter(line).let { if (it == size) 0 else it }

internal fun stepMatch(current: Int, count: Int, delta: Int): Int = Math.floorMod(current + delta, count)

@Stable
internal class TextFind {
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var result by mutableStateOf(TextMatches.NONE)
        private set
    var current by mutableIntStateOf(-1)
        private set

    val currentMatch: TextMatch? get() = result.matches.getOrNull(current)

    fun show(found: TextMatches, fromLine: Int) {
        result = found
        current = if (found.matches.isEmpty()) -1 else found.matches.nearestFrom(fromLine)
    }

    fun step(delta: Int) {
        val count = result.matches.size
        if (count > 0) current = stepMatch(current, count, delta)
    }

    fun close() {
        open = false
        query = ""
        result = TextMatches.NONE
        current = -1
    }
}
