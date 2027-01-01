package com.doggy.clip_manager.core.data.operation

import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

private const val CHECKED_AT_ONCE = 8 * 1024

internal class GzipPartsStream(private val compressed: BufferedInputStream) : InputStream() {
    private var part: InputStream? = partFromHere()

    var holdsMore = false
        private set

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        while (true) {
            val current = part ?: return -1
            val count = current.read(b, off, len)
            if (count >= 0) return count
            part = nextPart()
        }
    }

    override fun close() {
        part?.close()
        compressed.close()
    }

    private fun nextPart(): InputStream? {
        compressed.mark(1)
        val first = compressed.read()
        compressed.reset()
        return if (first > 0) readablePart() else null.also { holdsMore = compressed.holdsMoreThanZeros() }
    }

    private fun readablePart(): InputStream? = try {
        partFromHere()
    } catch (e: IOException) {
        holdsMore = true
        null
    }

    private fun partFromHere(): InputStream = GzipCompressorInputStream(
        object : FilterInputStream(compressed) {
            override fun close() = Unit
        },
    )
}

internal fun InputStream.holdsMoreThanZeros(): Boolean {
    val buffer = ByteArray(CHECKED_AT_ONCE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return false
        for (i in 0 until count) if (buffer[i] != 0.toByte()) return true
    }
}
