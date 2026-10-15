package com.doggy.clip_manager.core.data.metadata

import com.doggy.clip_manager.core.data.ContentFingerprint
import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** V1 (metamorphic), V2 (boundary vs in-test MessageDigest oracle), V7/Q1 (read-bytes bound). */
class ContentFingerprintTest {

    private fun fp(bytes: ByteArray) = ContentFingerprint.of(bytes.size.toLong()) { ByteArrayInputStream(bytes) }

    private val base = patternBytes(200_000)

    // ---- V1 ----

    @Test
    fun V1_MR_same_content_equalFingerprintAcrossIndependentStreams() {
        assertEquals(fp(base), fp(base.copyOf()))
    }

    @Test
    fun V1_MR_mid_diff_equal_bytesOutsideHeadAndTailDoNotChangeFingerprint() {
        // 65_536 = first byte after head, 134_463 = last byte before tail (200_000 - 65_536 = 134_464).
        for (index in listOf(65_536, 100_000, 134_463)) {
            val other = base.copyOf().also { it[index] = (it[index] + 1).toByte() }
            assertEquals("index=$index", fp(base), fp(other))
        }
    }

    @Test
    fun V1_MR_head_diff_firstByteChangeChangesFingerprint() {
        val other = base.copyOf().also { it[0] = (it[0] + 1).toByte() }
        assertNotEquals(fp(base), fp(other))
    }

    @Test
    fun V1_MR_tail_diff_lastByteChangeChangesFingerprint() {
        val other = base.copyOf().also { it[it.lastIndex] = (it[it.lastIndex] + 1).toByte() }
        assertNotEquals(fp(base), fp(other))
    }

    @Test
    fun V1_MR_size_diff_sameHeadAndTailDifferentSizeChangesFingerprint() {
        // One extra byte inserted in the middle: head and tail windows are byte-identical.
        val longer = base.copyOfRange(0, 100_000) + byteArrayOf(0x55) + base.copyOfRange(100_000, base.size)
        assertEquals(base.size + 1, longer.size)
        assertNotEquals(fp(base), fp(longer))
    }

    // ---- V2 ----

    @Test
    fun V2_boundarySizes_matchIndependentMessageDigestComputation() {
        val seen = mutableSetOf<String>()
        for (size in listOf(0, 1, 65_535, 65_536, 65_537, 131_071, 131_072, 131_073)) {
            val bytes = patternBytes(size, seed = 3)
            val expected = referenceFingerprint(bytes)
            val actual = fp(bytes)
            assertEquals("size=$size", expected, actual)
            assertTrue("size=$size must yield a distinct value", seen.add(actual))
        }
    }

    // ---- V7 / Q1 ----

    private class CountingStream(private val size: Long, private val counter: Counter) : InputStream() {
        class Counter { var opens = 0; var bytesRead = 0L }

        private var pos = 0L
        init { counter.opens++ }

        override fun read(): Int {
            if (pos >= size) return -1
            counter.bytesRead++
            return patternByte(pos++, 9).toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (pos >= size) return -1
            val n = minOf(len.toLong(), size - pos).toInt()
            for (i in 0 until n) b[off + i] = patternByte(pos + i, 9)
            pos += n
            counter.bytesRead += n
            return n
        }

        // Skipping is not reading; a conforming implementation may jump to the tail.
        override fun skip(n: Long): Long {
            val s = minOf(maxOf(n, 0L), size - pos)
            pos += s
            return s
        }

        override fun available(): Int = minOf(size - pos, Int.MAX_VALUE.toLong()).toInt()
    }

    @Test
    fun V7_tenMiBInput_readsAtMostTwoChunksAndStillMatchesOracle() {
        val size = 10L * 1024 * 1024
        val counter = CountingStream.Counter()

        val actual = ContentFingerprint.of(size) { CountingStream(size, counter) }

        assertTrue("bytes read=${counter.bytesRead} must be <= 131072", counter.bytesRead <= 131_072L)
        assertEquals(referenceFingerprint(size) { patternByte(it, 9) }, actual)
    }
}
