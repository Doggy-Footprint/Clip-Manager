package com.doggy.clip_manager.core.data.operation

import java.io.ByteArrayOutputStream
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

    fun tarGzThatStartsWithEmptyParts(target: File, count: Int): File = target.also { file ->
        val emptyPart = ByteArrayOutputStream().also { GZIPOutputStream(it).close() }.toByteArray()
        file.outputStream().buffered().use { out ->
            repeat(count) { out.write(emptyPart) }
            GZIPOutputStream(out).use { it.header("a.txt", TarConstants.LF_NORMAL, 0) }
        }
    }

    fun tarWithEveryKindOfHeaderBeforeALink(target: File, name: String, linkTarget: String): File = target.also { file ->
        file.outputStream().buffered().use { tar ->
            tar.described(TarConstants.LF_PAX_GLOBAL_EXTENDED_HEADER, paxRecord("comment=made for a test"))
            tar.described(TarConstants.LF_PAX_EXTENDED_HEADER_LC, paxRecord("mtime=1546300800"))
            tar.described(TarConstants.LF_GNUTYPE_LONGLINK, linkTarget)
            tar.described(TarConstants.LF_GNUTYPE_LONGNAME, name)
            tar.header("short", TarConstants.LF_SYMLINK, 0)
            tar.write(ByteArray(2 * RECORD_BYTES))
        }
    }

    fun tarWhoseSparseFileIsCutOff(target: File, segments: Int): File = target.also { file ->
        val map = (0 until segments).joinToString("", prefix = "$segments\n") { "$it\n1\n" }.toByteArray()
        file.outputStream().buffered().use { it.sparseHeaders(map, size = segments, stored = segments) }
    }

    fun tarWithASparseFile(target: File, segments: Int): File = target.also { file ->
        val map = (0 until segments).joinToString("", prefix = "$segments\n") { "${2 * it + 1}\n1\n" }.toByteArray()
        file.outputStream().buffered().use { tar ->
            tar.sparseHeaders(map, size = 2 * segments, stored = segments)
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

    private fun OutputStream.sparseHeaders(map: ByteArray, size: Int, stored: Int) {
        val facts = listOf("GNU.sparse.major=1", "GNU.sparse.minor=0", "GNU.sparse.name=disk.img", "GNU.sparse.realsize=$size")
        described(TarConstants.LF_PAX_EXTENDED_HEADER_LC, facts.joinToString("", transform = ::paxRecord))
        header("disk.img", TarConstants.LF_NORMAL, (map.size + paddingOf(map.size) + stored).toLong())
        padded(map)
    }

    private fun OutputStream.described(type: Byte, text: String) {
        header("about the next", type, text.length.toLong())
        padded(text.toByteArray())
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
