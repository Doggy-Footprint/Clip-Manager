package com.doggy.clip_manager.feature.videoplayer

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

private const val MAX_SUBTITLE_BYTES = 8L * 1024 * 1024
private val LEGACY_KOREAN_CHARSETS = listOf("x-windows-949", "MS949", "EUC-KR")
private val TIMING = Regex("""^(\d+):(\d{1,2}):(\d{1,2})[,.](\d{1,3})\s*-->\s*(\d+):(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")
private val INDEX = Regex("""^\d+$""")
private val MARKUP = Regex("""<[^>]*>|\{\\[^}]*\}""")

internal data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

internal data class ExternalSubtitles(val fileName: String, val track: SubtitleTrack)

internal class SubtitleTrack(cues: List<SubtitleCue>) {
    private val cues = cues.sortedBy { it.startMs }

    val isEmpty: Boolean get() = cues.isEmpty()

    fun textAt(positionMs: Long): String? = cues
        .filter { positionMs >= it.startMs && positionMs < it.endMs }
        .joinToString("\n") { it.text }
        .ifEmpty { null }
}

internal fun parseSrt(text: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    var timing: Pair<Long, Long>? = null
    val body = mutableListOf<String>()
    fun flush() {
        val (start, end) = timing ?: return
        val cueText = body.joinToString("\n").trim()
        if (end > start && cueText.isNotEmpty()) cues += SubtitleCue(start, end, cueText)
        timing = null
        body.clear()
    }
    for (raw in text.removePrefix("﻿").lines()) {
        val line = raw.trim()
        val match = TIMING.find(line)
        when {
            match != null -> {
                if (body.lastOrNull()?.matches(INDEX) == true) body.removeAt(body.lastIndex)
                flush()
                timing = match.millis(1) to match.millis(5)
            }
            line.isEmpty() -> flush()
            timing != null -> body += line.replace(MARKUP, "")
        }
    }
    flush()
    return cues
}

internal fun decodeSubtitle(bytes: ByteArray): String {
    val utf8 = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    return try {
        utf8.decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        val legacy = LEGACY_KOREAN_CHARSETS.firstOrNull(Charset::isSupported)?.let(Charset::forName) ?: Charsets.UTF_8
        String(bytes, legacy)
    }
}

private fun sidecarSubtitle(videoPath: String): File? {
    val video = File(videoPath)
    return File(video.parentFile, video.nameWithoutExtension + ".srt").takeIf { it.isFile }
}

internal fun loadSidecarSubtitles(videoPath: String): ExternalSubtitles? {
    val file = sidecarSubtitle(videoPath)?.takeIf { it.length() in 1..MAX_SUBTITLE_BYTES } ?: return null
    val bytes = try {
        file.readBytes()
    } catch (_: IOException) {
        return null
    }
    val track = SubtitleTrack(parseSrt(decodeSubtitle(bytes))).takeUnless { it.isEmpty } ?: return null
    return ExternalSubtitles(file.name, track)
}

private fun MatchResult.millis(first: Int): Long {
    val (h, m, s, fraction) = groupValues.subList(first, first + 4)
    return ((h.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1_000 + fraction.padEnd(3, '0').toLong()
}
