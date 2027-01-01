package com.doggy.clip_manager.core.data.operation

import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.GZIPOutputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarConstants

private const val RECORD_BYTES = 512
private const val XZ_STREAM_HEADER_BYTES = 12
private const val LZMA2_FILTER_ID = 0x21
private const val LZMA2_DICTIONARY_OF_1536_MIB = 37
private const val FILLED_AT_ONCE = 1 shl 20

object HostileTarFixtures {

    fun tarXzThatDeclaresA1536MibDictionary(target: File): File {
        val bytes = ArchiveFixtures.buildTarXz(target, mapOf("a.txt" to "a".toByteArray())).readBytes()
        val headerBytes = (bytes[XZ_STREAM_HEADER_BYTES].toInt() + 1) * 4
        val crcAt = XZ_STREAM_HEADER_BYTES + headerBytes - 4
        val filterAt = (XZ_STREAM_HEADER_BYTES + 2 until crcAt).first { bytes[it].toInt() == LZMA2_FILTER_ID && bytes[it + 1].toInt() == 1 }
        bytes[filterAt + 2] = LZMA2_DICTIONARY_OF_1536_MIB.toByte()
        val crc = CRC32().apply { update(bytes, XZ_STREAM_HEADER_BYTES, headerBytes - 4) }.value
        repeat(4) { bytes[crcAt + it] = (crc ushr (8 * it)).toByte() }
        target.writeBytes(bytes)
        return target
    }

    fun tarGzWithLongNames(target: File, names: Int, bytesPerName: Int): File = tarGz(target) {
        repeat(names) {
            filled(TarConstants.LF_GNUTYPE_LONGNAME, bytesPerName)
            header("a.txt", TarConstants.LF_NORMAL, 0)
        }
    }

    fun tarGzWithAPaxValue(target: File, bytes: Int): File = tarGz(target) {
        val start = "$bytes comment=".toByteArray()
        header("pax", TarConstants.LF_PAX_EXTENDED_HEADER_LC, bytes.toLong())
        write(start)
        fill(bytes - start.size - 1)
        write('\n'.code)
        write(ByteArray(paddingOf(bytes)))
        header("a.txt", TarConstants.LF_NORMAL, 0)
    }

    fun tarGzWithLongNameHeadersInARow(target: File, count: Int): File = tarGz(target) {
        repeat(count) { header("././@LongLink", TarConstants.LF_GNUTYPE_LONGNAME, 0) }
        header("a.txt", TarConstants.LF_NORMAL, 0)
    }

    fun tarWithASparseFile(target: File, segments: Int): File = target.also { file ->
        val map = (0 until segments).joinToString("", prefix = "$segments\n") { "${2 * it + 1}\n1\n" }.toByteArray()
        val pax = listOf("GNU.sparse.major=1", "GNU.sparse.minor=0", "GNU.sparse.name=disk.img", "GNU.sparse.realsize=${2 * segments}")
            .joinToString("", transform = ::paxRecord).toByteArray()
        file.outputStream().buffered().use { tar ->
            tar.header("pax", TarConstants.LF_PAX_EXTENDED_HEADER_LC, pax.size.toLong())
            tar.padded(pax)
            tar.header("disk.img", TarConstants.LF_NORMAL, (map.size + paddingOf(map.size) + segments).toLong())
            tar.padded(map)
            tar.padded(ByteArray(segments) { 1 })
            tar.write(ByteArray(2 * RECORD_BYTES))
        }
    }

    private fun tarGz(target: File, write: OutputStream.() -> Unit): File = target.also { file ->
        GZIPOutputStream(file.outputStream(), 1 shl 16).use {
            it.write()
            it.write(ByteArray(2 * RECORD_BYTES))
        }
    }

    private fun paxRecord(keyAndValue: String): String {
        val rest = " $keyAndValue\n"
        return "${generateSequence(rest.length) { rest.length + "$it".length }.zipWithNext().first { (a, b) -> a == b }.first}$rest"
    }

    private fun paddingOf(bytes: Int): Int = (RECORD_BYTES - bytes % RECORD_BYTES) % RECORD_BYTES

    private fun OutputStream.header(name: String, type: Byte, size: Long) {
        write(ByteArray(RECORD_BYTES).also { TarArchiveEntry(name, type).apply { this.size = size }.writeEntryHeader(it) })
    }

    private fun OutputStream.padded(bytes: ByteArray) {
        write(bytes)
        write(ByteArray(paddingOf(bytes.size)))
    }

    private fun OutputStream.filled(type: Byte, bytes: Int) {
        header("././@LongLink", type, bytes.toLong())
        fill(bytes)
        write(ByteArray(paddingOf(bytes)))
    }

    private fun OutputStream.fill(bytes: Int) {
        val block = ByteArray(FILLED_AT_ONCE) { 'a'.code.toByte() }
        for (start in 0 until bytes step FILLED_AT_ONCE) write(block, 0, minOf(FILLED_AT_ONCE, bytes - start))
    }
}
