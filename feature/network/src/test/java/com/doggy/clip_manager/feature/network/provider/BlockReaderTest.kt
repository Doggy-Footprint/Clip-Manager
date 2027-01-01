package com.doggy.clip_manager.feature.network.provider

import com.doggy.clip_manager.feature.network.FakeFile
import com.doggy.clip_manager.feature.network.RemoteException
import com.doggy.clip_manager.feature.network.RemoteFailure
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockReaderTest {
    private val content = ByteArray(1_000) { it.toByte() }

    private fun fileOf(claimedSize: Long = 1_000L, failAt: Long = Long.MAX_VALUE) = FakeFile(content, claimedSize, failAt)

    private fun BlockReader.bytes(position: Long, count: Int): ByteArray = ByteArray(count).let { it.copyOf(read(position, it, count)) }

    @Test
    fun `reads that follow each other ask the server once per block`() {
        val file = fileOf()
        val reader = BlockReader(file, blockBytes = 400)

        val read = (0L until 1_000L step 100L).map { reader.bytes(it, 100) }.reduce(ByteArray::plus)

        assertArrayEquals(content, read)
        assertEquals(listOf(0L to 400, 400L to 400, 800L to 200), file.reads)
    }

    @Test
    fun `a read over the edge of a block is complete`() {
        assertArrayEquals(content.copyOfRange(350, 950), BlockReader(fileOf(), blockBytes = 400).bytes(350L, 600))
    }

    @Test
    fun `a jump back and forth reads the right bytes`() {
        val reader = BlockReader(fileOf(), blockBytes = 100)

        assertArrayEquals(content.copyOfRange(900, 910), reader.bytes(900L, 10))
        assertArrayEquals(content.copyOfRange(5, 15), reader.bytes(5L, 10))
    }

    @Test
    fun `nothing is read after the announced size`() {
        val file = fileOf(claimedSize = 100L)
        val reader = BlockReader(file, blockBytes = 400)

        assertEquals(20, reader.bytes(80L, 50).size)
        assertEquals(0, reader.bytes(100L, 50).size)
        assertEquals(listOf(80L to 20), file.reads)
    }

    @Test
    fun `a file that ends before the announced size is a failure`() {
        val reader = BlockReader(fileOf(claimedSize = 2_000L), blockBytes = 400)

        assertEquals(RemoteFailure.CONNECTION_LOST, assertThrows(RemoteException::class.java) { reader.bytes(1_000L, 10) }.failure)
    }

    @Test
    fun `a failed read does not leave old bytes behind`() {
        val reader = BlockReader(fileOf(failAt = 500L), blockBytes = 400)
        reader.bytes(0L, 400)

        assertThrows(RemoteException::class.java) { reader.bytes(600L, 10) }
        assertArrayEquals(content.copyOfRange(0, 10), reader.bytes(0L, 10))
    }

    @Test
    fun `a whole file that loses the server ends in a failure and not in a short file`() {
        val reader = BlockReader(fileOf(failAt = 500L), blockBytes = 100)
        val received = ByteArrayOutputStream()

        assertThrows(RemoteException::class.java) { reader.writeTo(received) }
        assertTrue(received.size() < content.size)
    }
}
