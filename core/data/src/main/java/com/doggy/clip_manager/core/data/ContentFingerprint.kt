package com.doggy.clip_manager.core.data

import java.io.EOFException
import java.io.InputStream
import java.security.MessageDigest

object ContentFingerprint {
    const val CHUNK = 65536

    /** Reads at most 2 * [CHUNK] bytes of [open]'s stream regardless of [size]; the middle is skipped. */
    fun of(size: Long, open: () -> InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(ByteArray(8) { (size ushr (8 * it)).toByte() })
        if (size > 0) {
            open().use { input ->
                val headLength = minOf(CHUNK.toLong(), size).toInt()
                val buffer = ByteArray(CHUNK)
                readFully(input, buffer, headLength)
                digest.update(buffer, 0, headLength)
                if (size > CHUNK) {
                    val tailLength = minOf(CHUNK.toLong(), size - CHUNK).toInt()
                    skipFully(input, size - tailLength - CHUNK)
                    readFully(input, buffer, tailLength)
                    digest.update(buffer, 0, tailLength)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readFully(input: InputStream, buffer: ByteArray, length: Int) {
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read < 0) throw EOFException("file shorter than its reported size")
            offset += read
        }
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                // skip() may legally return 0 without being at EOF; a single-byte read distinguishes the two.
                if (input.read() < 0) throw EOFException("file shorter than its reported size")
                remaining--
            }
        }
    }
}
