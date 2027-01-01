package com.doggy.clip_manager.core.model

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

private const val UTF_16_LEAST_NUL_SHARE = 0.05f
private const val UTF_16_LEAST_NUL_LEAD = 2
private const val ASCII_END = 0x80

private enum class ByteOrderMark(val charset: Charset, vararg mark: Int) {
    UTF_8(Charsets.UTF_8, 0xEF, 0xBB, 0xBF),
    UTF_16_LITTLE(Charsets.UTF_16LE, 0xFF, 0xFE),
    UTF_16_BIG(Charsets.UTF_16BE, 0xFE, 0xFF),
    ;

    val bytes = ByteArray(mark.size) { mark[it].toByte() }

    fun opens(text: ByteArray) = text.size >= bytes.size && bytes.indices.all { text[it] == bytes[it] }
}

private enum class DoubleByteCharset(
    names: List<String>,
    private val leads: List<IntRange>,
    private val trails: List<IntRange>,
    private val everydayLeads: List<IntRange>,
    private val everydayTrails: IntRange,
) {
    KOREAN(
        names = listOf("x-windows-949", "MS949", "windows-949", "EUC-KR"),
        leads = listOf(0x81..0xFE),
        trails = listOf(0x41..0x5A, 0x61..0x7A, 0x81..0xFE),
        everydayLeads = listOf(0xA1..0xC8),
        everydayTrails = 0xA1..0xFE,
    ),
    JAPANESE(
        names = listOf("windows-31j", "Shift_JIS"),
        leads = listOf(0x81..0x9F, 0xE0..0xFC),
        trails = listOf(0x40..0x7E, 0x80..0xFC),
        everydayLeads = listOf(0x81..0x9F, 0xE0..0xEA),
        everydayTrails = 0x40..0xFC,
    ),
    ;

    val charset: Charset by lazy { Charset.forName(names.firstOrNull(Charset::isSupported) ?: names.last()) }

    fun everydayShare(text: ByteArray): Float {
        var everyday = 0
        var all = 0
        var index = 0
        while (index < text.size) {
            val lead = text.unsigned(index)
            val trail = if (index + 1 < text.size) text.unsigned(index + 1) else 0
            val length = if (leads.any { lead in it } && trails.any { trail in it }) 2 else 1
            if (lead >= ASCII_END) {
                all += length
                if (length == 2 && everydayLeads.any { lead in it } && trail in everydayTrails) everyday += length
            }
            index += length
        }
        return if (all == 0) 0f else everyday.toFloat() / all
    }
}

fun decodeSubtitle(bytes: ByteArray): String {
    val mark = ByteOrderMark.entries.firstOrNull { it.opens(bytes) }
    if (mark != null) return String(bytes, mark.bytes.size, bytes.size - mark.bytes.size, mark.charset)
    unmarkedUtf16(bytes)?.let { return String(bytes, it) }
    return strictUtf8(bytes) ?: String(bytes, DoubleByteCharset.entries.maxBy { it.everydayShare(bytes) }.charset)
}

private fun unmarkedUtf16(bytes: ByteArray): Charset? {
    val highNuls = bytes.indices.count { it % 2 == 0 && bytes[it] == 0.toByte() }
    val lowNuls = bytes.indices.count { it % 2 == 1 && bytes[it] == 0.toByte() }
    return when {
        highNuls + lowNuls <= bytes.size * UTF_16_LEAST_NUL_SHARE -> null
        highNuls > lowNuls * UTF_16_LEAST_NUL_LEAD -> Charsets.UTF_16BE
        lowNuls > highNuls * UTF_16_LEAST_NUL_LEAD -> Charsets.UTF_16LE
        else -> null
    }
}

private fun strictUtf8(bytes: ByteArray): String? = try {
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
} catch (_: CharacterCodingException) {
    null
}

private fun ByteArray.unsigned(index: Int) = this[index].toInt() and 0xFF
