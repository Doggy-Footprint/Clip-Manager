package com.doggy.clip_manager.feature.documentviewer.text

import java.nio.charset.Charset

private val KOREAN_CHARSET_NAMES = listOf("x-windows-949", "windows-949", "MS949", "EUC-KR")

private fun koreanCharset(): Charset = Charset.forName(KOREAN_CHARSET_NAMES.first(Charset::isSupported))

internal enum class TextEncoding(val charset: Charset, val bomLength: Int) {
    UTF_8(Charsets.UTF_8, 0),
    UTF_8_BOM(Charsets.UTF_8, 3),
    UTF_16LE(Charsets.UTF_16LE, 2),
    UTF_16BE(Charsets.UTF_16BE, 2),
    KOREAN(koreanCharset(), 0),
    ;

    companion object {
        fun detect(head: ByteArray, length: Int = head.size, endOfFile: Boolean = true): TextEncoding = when {
            head.startsWith(length, 0xEF, 0xBB, 0xBF) -> UTF_8_BOM
            head.startsWith(length, 0xFF, 0xFE) -> UTF_16LE
            head.startsWith(length, 0xFE, 0xFF) -> UTF_16BE
            isUtf8(head, length, endOfFile) -> UTF_8
            else -> KOREAN
        }
    }
}

internal fun decodeText(bytes: ByteArray): String {
    val encoding = TextEncoding.detect(bytes)
    return String(bytes, encoding.bomLength, bytes.size - encoding.bomLength, encoding.charset)
}

private fun ByteArray.startsWith(length: Int, vararg prefix: Int): Boolean =
    length >= prefix.size && prefix.indices.all { (this[it].toInt() and 0xFF) == prefix[it] }

private val CONTINUATION = 0x80..0xBF

internal fun isUtf8(bytes: ByteArray, length: Int, endOfFile: Boolean): Boolean {
    var i = 0
    while (i < length) {
        val lead = bytes[i].toInt() and 0xFF
        val trailing = when (lead) {
            in 0x00..0x7F -> 0
            in 0xC2..0xDF -> 1
            in 0xE0..0xEF -> 2
            in 0xF0..0xF4 -> 3
            else -> return false
        }
        val second = when (lead) {
            0xE0 -> 0xA0..0xBF
            0xED -> 0x80..0x9F
            0xF0 -> 0x90..0xBF
            0xF4 -> 0x80..0x8F
            else -> CONTINUATION
        }
        for (k in 1..trailing) {
            if (i + k >= length) return !endOfFile
            if ((bytes[i + k].toInt() and 0xFF) !in if (k == 1) second else CONTINUATION) return false
        }
        i += trailing + 1
    }
    return true
}
