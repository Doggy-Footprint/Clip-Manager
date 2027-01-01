package com.doggy.clip_manager.core.data.operation

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

private const val BLOCK_START = 0x314159265359L
private const val STREAM_END = 0x177245385090L
private const val BZIP2_CRC_OF_A = 0x19939B6BL

object HostileSevenZFixtures {

    fun sevenZWithEmptyBzip2Blocks(target: File, count: Int): File {
        val packed = bzip2OfAnA(emptyBlocks = count)
        val header = bytes(0x01, 0x04, 0x06, 0x00, 0x01, 0x09) + number(packed.size) + bytes(0x00) +
            bytes(0x07, 0x0B, 0x01, 0x00, 0x01, 0x03, 0x04, 0x02, 0x02, 0x0C, 0x02, 0x00, 0x08, 0x00, 0x00) +
            bytes(0x05, 0x01, 0x11, 0x0D, 0x00) + "a.txt\u0000".toByteArray(Charsets.UTF_16LE) + bytes(0x00, 0x00)
        val start = littleEndian(20).putLong(packed.size.toLong()).putLong(header.size.toLong()).putInt(crcOf(header)).array()
        val signature = bytes('7'.code, 'z'.code, 0xBC, 0xAF, 0x27, 0x1C, 0x00, 0x04)
        target.writeBytes(signature + littleEndian(4).putInt(crcOf(start)).array() + start + packed + header)
        return target
    }

    private fun bzip2OfAnA(emptyBlocks: Int): ByteArray = BitWriter().apply {
        write(32, 0x425A6831)
        block(BZIP2_CRC_OF_A) { write(2, 0b00) }
        repeat(emptyBlocks) { block(0) {} }
        write(48, STREAM_END)
        write(32, Integer.rotateLeft(BZIP2_CRC_OF_A.toInt(), emptyBlocks).toLong())
    }.padded()

    private fun BitWriter.block(crc: Long, symbols: () -> Unit) {
        write(48, BLOCK_START)
        write(32, crc)
        write(25, 0)
        write(16, 1L shl (15 - 'a'.code / 16))
        write(16, 1L shl (15 - 'a'.code % 16))
        write(3, 2)
        write(15, 1)
        write(1, 0)
        repeat(2) {
            write(5, 2)
            write(3, 0)
        }
        symbols()
        write(2, 0b10)
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun number(value: Int) = bytes(0xE0 or (value ushr 24), value and 0xFF, value ushr 8 and 0xFF, value ushr 16 and 0xFF)

    private fun littleEndian(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

    private fun crcOf(bytes: ByteArray): Int = CRC32().apply { update(bytes) }.value.toInt()
}

private class BitWriter {
    private val out = ByteArrayOutputStream()
    private var pending = 0
    private var count = 0

    fun write(bits: Int, value: Long) {
        for (bit in bits - 1 downTo 0) {
            pending = pending shl 1 or (value ushr bit and 1).toInt()
            if (++count == Byte.SIZE_BITS) {
                out.write(pending)
                pending = 0
                count = 0
            }
        }
    }

    fun padded(): ByteArray {
        while (count != 0) write(1, 0)
        return out.toByteArray()
    }
}
