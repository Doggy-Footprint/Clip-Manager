package com.doggy.clip_manager.feature.documentviewer.text

private const val LF = 0x0A
private const val CR = 0x0D
private val LOW_SURROGATES = 0xDC00..0xDFFF

internal fun interface LineStarts {
    fun lineStartsAt(offset: Long)
}

internal class LineSplitter(private val encoding: TextEncoding, private val maxLineBytes: Int) {
    private var lineBytes = 0
    private var inDoubleByte = false
    private var pendingByte = -1

    fun feed(bytes: ByteArray, length: Int, position: Long, starts: LineStarts) {
        when (encoding) {
            TextEncoding.UTF_16LE, TextEncoding.UTF_16BE -> feedUtf16(bytes, length, position, starts)
            TextEncoding.UTF_8, TextEncoding.UTF_8_BOM, TextEncoding.KOREAN -> feedBytes(bytes, length, position, starts)
        }
    }

    private fun feedBytes(bytes: ByteArray, length: Int, position: Long, starts: LineStarts) {
        val korean = encoding == TextEncoding.KOREAN
        for (i in 0 until length) {
            val byte = bytes[i].toInt() and 0xFF
            val startsCharacter = if (korean) !inDoubleByte else (byte and 0xC0) != 0x80
            if (lineBytes >= maxLineBytes && byte != LF && byte != CR && startsCharacter) {
                starts.lineStartsAt(position + i)
                lineBytes = 0
            }
            lineBytes++
            if (byte == LF) {
                starts.lineStartsAt(position + i + 1)
                lineBytes = 0
                inDoubleByte = false
            } else if (korean) {
                inDoubleByte = !inDoubleByte && byte >= 0x81
            }
        }
    }

    private fun feedUtf16(bytes: ByteArray, length: Int, position: Long, starts: LineStarts) {
        var i = 0
        if (pendingByte >= 0 && length > 0) {
            unit(pendingByte, bytes[0].toInt() and 0xFF, position - 1, starts)
            pendingByte = -1
            i = 1
        }
        while (i + 1 < length) {
            unit(bytes[i].toInt() and 0xFF, bytes[i + 1].toInt() and 0xFF, position + i, starts)
            i += 2
        }
        if (i < length) pendingByte = bytes[i].toInt() and 0xFF
    }

    private fun unit(first: Int, second: Int, offset: Long, starts: LineStarts) {
        val unit = if (encoding == TextEncoding.UTF_16LE) first or (second shl 8) else (first shl 8) or second
        if (lineBytes >= maxLineBytes && unit != LF && unit != CR && unit !in LOW_SURROGATES) {
            starts.lineStartsAt(offset)
            lineBytes = 0
        }
        lineBytes += 2
        if (unit == LF) {
            starts.lineStartsAt(offset + 2)
            lineBytes = 0
        }
    }
}

internal fun splitLines(bytes: ByteArray, length: Int, encoding: TextEncoding, maxLineBytes: Int): List<String> {
    if (length == 0) return emptyList()
    val starts = mutableListOf(0)
    LineSplitter(encoding, maxLineBytes).feed(bytes, length, 0L) { if (it < length) starts += it.toInt() }
    return starts.mapIndexed { i, start ->
        val end = starts.getOrElse(i + 1) { length }
        String(bytes, start, end - start, encoding.charset).removeSuffix("\n").removeSuffix("\r")
    }
}
