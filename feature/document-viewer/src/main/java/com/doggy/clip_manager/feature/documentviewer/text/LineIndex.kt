package com.doggy.clip_manager.feature.documentviewer.text

internal class LineIndex(
    private val blockStarts: LongArray,
    private val blockCount: Int,
    private val totalLines: Int,
    private val fileLength: Long,
    val linesPerBlock: Int,
    val complete: Boolean,
) {
    val lineCount: Int = if (complete) totalLines else (blockCount - 1).coerceAtLeast(0) * linesPerBlock

    fun blockOf(line: Int): Int = line / linesPerBlock

    fun blockBytes(block: Int): LongRange {
        val end = if (block + 1 < blockCount) blockStarts[block + 1] else fileLength
        return blockStarts[block] until end
    }

    companion object {
        val EMPTY = LineIndex(LongArray(0), 0, 0, 0L, 1, complete = false)
    }
}

internal class LineIndexer(
    private val fileLength: Long,
    encoding: TextEncoding,
    maxLineBytes: Int,
    private val linesPerBlock: Int,
) {
    private val splitter = LineSplitter(encoding, maxLineBytes)
    private val record = LineStarts { if (it < fileLength) addLine(it) }
    private var blockStarts = LongArray(64)
    private var blockCount = 0
    private var lineCount = 0
    private var position = encoding.bomLength.toLong()

    init {
        record.lineStartsAt(position)
    }

    fun feed(bytes: ByteArray, length: Int) {
        splitter.feed(bytes, length, position, record)
        position += length
    }

    fun snapshot(complete: Boolean): LineIndex = LineIndex(blockStarts, blockCount, lineCount, fileLength, linesPerBlock, complete)

    private fun addLine(start: Long) {
        if (lineCount % linesPerBlock == 0) {
            if (blockCount == blockStarts.size) blockStarts = blockStarts.copyOf(blockCount * 2)
            blockStarts[blockCount++] = start
        }
        lineCount++
    }
}
