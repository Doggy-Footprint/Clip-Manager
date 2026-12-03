package com.doggy.clip_manager.feature.documentviewer.text

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Test

class LineSplitterTest {
    private fun starts(text: ByteArray, encoding: TextEncoding, maxLineBytes: Int = 4096, chunk: Int = text.size): List<Long> {
        val found = mutableListOf<Long>()
        val splitter = LineSplitter(encoding, maxLineBytes)
        text.toList().chunked(chunk.coerceAtLeast(1)).fold(0L) { position, piece ->
            splitter.feed(piece.toByteArray(), piece.size, position) { found += it }
            position + piece.size
        }
        return found
    }

    private fun lines(text: ByteArray, encoding: TextEncoding = TextEncoding.UTF_8, maxLineBytes: Int = 4096) =
        splitLines(text, text.size, encoding, maxLineBytes)

    private fun index(text: ByteArray, encoding: TextEncoding = TextEncoding.UTF_8, linesPerBlock: Int = 2, chunk: Int = text.size): LineIndex {
        val indexer = LineIndexer(text.size.toLong(), encoding, 4096, linesPerBlock)
        val body = text.copyOfRange(encoding.bomLength, text.size)
        body.toList().chunked(chunk.coerceAtLeast(1)).forEach { indexer.feed(it.toByteArray(), it.size) }
        return indexer.snapshot(complete = true)
    }

    @Test
    fun eachNewline_startsALineAfterIt() {
        assertEquals(listOf(3L, 6L), starts("ab\ncd\n".toByteArray(), TextEncoding.UTF_8))
    }

    @Test
    fun chunkBoundaries_doNotChangeWhereLinesStart() {
        val text = "ab\ncd\r\nef\n한글\nx".toByteArray()
        val whole = starts(text, TextEncoding.UTF_8)
        (1..text.size).forEach { assertEquals("chunk $it", whole, starts(text, TextEncoding.UTF_8, chunk = it)) }
        val utf16 = "ab\n한\r\nc".toByteArray(Charsets.UTF_16LE)
        val whole16 = starts(utf16, TextEncoding.UTF_16LE)
        assertEquals(listOf(6L, 12L), whole16)
        (1..utf16.size).forEach { assertEquals("chunk $it", whole16, starts(utf16, TextEncoding.UTF_16LE, chunk = it)) }
    }

    @Test
    fun crlfLines_dropTheCarriageReturn() {
        assertEquals(listOf("a", "b", ""), lines("a\r\nb\r\n\r\n".toByteArray()))
    }

    @Test
    fun lastLineWithoutNewline_isStillALine() {
        assertEquals(listOf("a", "b"), lines("a\nb".toByteArray()))
        assertEquals(listOf("a", "b"), lines("a\nb\n".toByteArray()))
        assertEquals(2, index("a\nb".toByteArray()).lineCount)
        assertEquals(2, index("a\nb\n".toByteArray()).lineCount)
        assertEquals(1, index("\n".toByteArray()).lineCount)
        assertEquals(0, index(ByteArray(0)).lineCount)
    }

    @Test
    fun overlongLines_breakOnlyBetweenCharacters() {
        assertEquals(listOf("abcd", "efgh", "ij"), lines("abcdefghij".toByteArray(), maxLineBytes = 4))
        assertEquals(listOf("가나", "다"), lines("가나다".toByteArray(), maxLineBytes = 4))
        val korean = TextEncoding.KOREAN
        assertEquals(listOf("가나", "다"), lines("가나다".toByteArray(korean.charset), korean, maxLineBytes = 3))
        val utf16 = TextEncoding.UTF_16BE
        assertEquals(listOf("a😀", "b"), lines("a😀b".toByteArray(utf16.charset), utf16, maxLineBytes = 4))
    }

    @Test
    fun eucKrLines_splitOnNewlinesOnly() {
        val korean = TextEncoding.KOREAN
        val text = "첫 줄\n둘째 줄\r\n셋".toByteArray(Charset.forName("EUC-KR"))
        assertEquals(listOf("첫 줄", "둘째 줄", "셋"), lines(text, korean))
    }

    @Test
    fun blocks_coverEveryLineWithTheirByteRanges() {
        val text = "l0\nl1\nl2\nl3\nl4".toByteArray()
        val index = index(text, chunk = 3)
        assertEquals(5, index.lineCount)
        val decoded = (0 until 3).flatMap { block ->
            val range = index.blockBytes(block)
            lines(text.copyOfRange(range.first.toInt(), range.last.toInt() + 1))
        }
        assertEquals(listOf("l0", "l1", "l2", "l3", "l4"), decoded)
    }

    @Test
    fun bom_isNotPartOfTheFirstLine() {
        val text = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "가\n나".toByteArray(Charsets.UTF_16BE)
        val index = index(text, TextEncoding.UTF_16BE, linesPerBlock = 1)
        assertEquals(2, index.lineCount)
        assertEquals(2L..5L, index.blockBytes(0))
        assertEquals(6L..7L, index.blockBytes(1))
    }

    @Test
    fun anIndexStillBeingBuilt_exposesOnlyFinishedBlocks() {
        val text = "a\nb\nc\nd\ne".toByteArray()
        val indexer = LineIndexer(text.size.toLong(), TextEncoding.UTF_8, 4096, linesPerBlock = 2)
        indexer.feed(text, 6)
        assertEquals(2, indexer.snapshot(complete = false).lineCount)
        indexer.feed(text.copyOfRange(6, text.size), text.size - 6)
        assertEquals(5, indexer.snapshot(complete = true).lineCount)
    }
}
