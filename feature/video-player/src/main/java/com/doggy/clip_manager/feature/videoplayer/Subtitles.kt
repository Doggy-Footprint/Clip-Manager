package com.doggy.clip_manager.feature.videoplayer

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

internal const val MAX_SUBTITLE_BYTES = 8L * 1024 * 1024
private const val SNIFF_BYTES = 4_096
private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
private val UTF16LE_BOM = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
private val UTF16BE_BOM = byteArrayOf(0xFE.toByte(), 0xFF.toByte())
private val LANGUAGE_TAG = Regex("""[A-Za-z]{2,3}([-_][A-Za-z0-9]{2,8})*""")
private val LEGACY_KOREAN_CHARSETS = listOf("x-windows-949", "MS949", "EUC-KR")
private val TIMING = Regex("""^(\d+):(\d{1,2}):(\d{1,2})[,.](\d{1,3})\s*-->\s*(\d+):(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")
private val INDEX = Regex("""^\d+$""")
private val MARKUP = Regex("""<[^>]*>|\{\\[^}]*\}""")
private val ENTITY = Regex("""&(?:([A-Za-z]+)|#(\d+)|#[xX]([0-9A-Fa-f]+));""")
private val SURROGATES = Character.MIN_SURROGATE.code..Character.MAX_SURROGATE.code
private val NAMED_ENTITIES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "nbsp" to " ", "quot" to "\"", "apos" to "'", "lrm" to "", "rlm" to "")

internal data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

internal data class ExternalSubtitles(val key: String, val label: String, val language: String?, val track: SubtitleTrack)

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
    for (raw in text.lines()) {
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
    unicodeCharset(bytes)?.let { (charset, bomSize) -> return String(bytes, bomSize, bytes.size - bomSize, charset) }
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

private fun unicodeCharset(bytes: ByteArray): Pair<Charset, Int>? = when {
    bytes.startsWith(UTF8_BOM) -> Charsets.UTF_8 to UTF8_BOM.size
    bytes.startsWith(UTF16LE_BOM) -> Charsets.UTF_16LE to UTF16LE_BOM.size
    bytes.startsWith(UTF16BE_BOM) -> Charsets.UTF_16BE to UTF16BE_BOM.size
    else -> utf16WithoutBom(bytes)?.let { it to 0 }
}

private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
    size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

private fun utf16WithoutBom(bytes: ByteArray): Charset? {
    val pairs = minOf(bytes.size, SNIFF_BYTES) / 2
    val highZeros = (0 until pairs).count { bytes[2 * it + 1] == 0.toByte() }
    val lowZeros = (0 until pairs).count { bytes[2 * it] == 0.toByte() }
    return when {
        highZeros * 10 >= pairs && highZeros > lowZeros * 4 -> Charsets.UTF_16LE
        lowZeros * 10 >= pairs && lowZeros > highZeros * 4 -> Charsets.UTF_16BE
        else -> null
    }
}

private data class Sidecar(val file: File, val language: String?)

private fun sidecars(videoPath: String): List<Sidecar> {
    val video = File(videoPath)
    val stem = video.nameWithoutExtension
    return video.parentFile?.listFiles().orEmpty().mapNotNull { file ->
        val name = file.nameWithoutExtension
        val tag = name.removePrefix("$stem.")
        when {
            !file.isFile || SubtitleFormat.of(file.name) == null -> null
            name == stem -> Sidecar(file, language = null)
            name.startsWith("$stem.") && LANGUAGE_TAG.matches(tag) -> languageCode(tag)?.let { Sidecar(file, it) }
            else -> null
        }
    }
}

internal fun parseSubtitleFile(
    fileName: String,
    bytes: ByteArray,
    fileLanguage: String? = null,
    source: String = fileName,
): List<ExternalSubtitles> {
    val format = SubtitleFormat.of(fileName) ?: return emptyList()
    return format.parse(decodeSubtitle(bytes)).mapNotNull { parsed ->
        val track = SubtitleTrack(parsed.cues).takeUnless { it.isEmpty } ?: return@mapNotNull null
        ExternalSubtitles(
            key = listOfNotNull(source, parsed.id).joinToString("#"),
            label = listOfNotNull(fileName, languageName(parsed.language) ?: parsed.name).joinToString(" · "),
            language = languageCode(parsed.language) ?: fileLanguage,
            track = track,
        )
    }
}

private fun loadSidecar(sidecar: Sidecar): List<ExternalSubtitles> {
    if (sidecar.file.length() !in 1..MAX_SUBTITLE_BYTES) return emptyList()
    val bytes = try {
        sidecar.file.readBytes()
    } catch (_: IOException) {
        return emptyList()
    }
    return parseSubtitleFile(sidecar.file.name, bytes, sidecar.language)
}

internal fun loadSidecarSubtitles(videoPath: String, deviceLanguage: String): List<ExternalSubtitles> =
    sidecars(videoPath)
        .sortedBy { it.file.name }
        .flatMap(::loadSidecar)
        .sortedByLanguage(deviceLanguage)

internal fun List<ExternalSubtitles>.sortedByLanguage(deviceLanguage: String): List<ExternalSubtitles> {
    val device = languageCode(deviceLanguage)
    return sortedBy { subtitles ->
        when (subtitles.language) {
            device -> 0
            null -> 1
            else -> 2
        }
    }
}

internal fun MatchResult.millis(first: Int): Long {
    val (h, m, s, fraction) = groupValues.subList(first, first + 4)
    return ((h.ifEmpty { "0" }.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1_000 + fraction.padEnd(3, '0').toLong()
}

internal fun decodeEntities(text: String): String = ENTITY.replace(text) { entity ->
    val (name, decimal, hex) = entity.destructured
    when {
        decimal.isNotEmpty() -> decimal.toIntOrNull()?.let(::characterOf)
        hex.isNotEmpty() -> hex.toIntOrNull(16)?.let(::characterOf)
        else -> NAMED_ENTITIES[name.lowercase()]
    } ?: entity.value
}

private fun characterOf(codePoint: Int): String? = codePoint
    .takeIf { it in 1..Character.MAX_CODE_POINT && it !in SURROGATES }
    ?.let { String(Character.toChars(it)) }
