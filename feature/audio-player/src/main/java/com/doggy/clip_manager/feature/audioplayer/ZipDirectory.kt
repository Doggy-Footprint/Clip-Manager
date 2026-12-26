package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.core.data.operation.ArchiveException
import com.doggy.clip_manager.core.data.operation.ArchiveFailure
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal const val MAX_ZIP_ENTRIES = 10_000
internal const val MAX_ZIP_DIRECTORY_BYTES = 4L * 1024 * 1024

private const val END_RECORD_BYTES = 22
private const val LONGEST_COMMENT = 0xFFFF
private const val END_SIGNATURE = 0x06054b50
private const val ZIP64_LOCATOR_BYTES = 20
private const val ZIP64_LOCATOR_SIGNATURE = 0x07064b50
private const val ZIP64_END_BYTES = 56
private const val ZIP64_END_SIGNATURE = 0x06064b50
private const val ZIP64_END_FIXED_SIZE = 44L

private class ZipDirectory(val entries: Long, val start: Long, val end: Long)

internal fun requireSmallDirectory(zip: File) {
    val directory = RandomAccessFile(zip, "r").use { it.directory() } ?: throw ArchiveException(ArchiveFailure.CORRUPT)
    if (directory.entries > MAX_ZIP_ENTRIES || directory.end - directory.start > MAX_ZIP_DIRECTORY_BYTES) {
        throw ArchiveException(ArchiveFailure.TOO_LARGE)
    }
}

private fun RandomAccessFile.directory(): ZipDirectory? {
    val tailStart = (length() - END_RECORD_BYTES - LONGEST_COMMENT).coerceAtLeast(0L)
    val tail = read(tailStart, (length() - tailStart).toInt())
    val endAt = (tail.limit() - END_RECORD_BYTES downTo 0).firstOrNull { tail.getInt(it) == END_SIGNATURE } ?: return null
    val end = tailStart + endAt
    val plain = ZipDirectory(tail.getShort(endAt + 10).toLong() and 0xFFFF, tail.getInt(endAt + 16).toLong() and 0xFFFFFFFF, end)
    val zip64 = zip64DirectoryBefore(end) ?: return plain
    return ZipDirectory(maxOf(plain.entries, zip64.entries), zip64.start, end)
}

private fun RandomAccessFile.zip64DirectoryBefore(end: Long): ZipDirectory? {
    if (end < ZIP64_LOCATOR_BYTES) return null
    val locator = read(end - ZIP64_LOCATOR_BYTES, ZIP64_LOCATOR_BYTES)
    if (locator.getInt(0) != ZIP64_LOCATOR_SIGNATURE) return null
    val recordAt = locator.getLong(8)
    if (recordAt !in 0..length() - ZIP64_END_BYTES) throw ArchiveException(ArchiveFailure.CORRUPT)
    val record = read(recordAt, ZIP64_END_BYTES)
    val declaredSize = record.getLong(4)
    val entries = record.getLong(32)
    if (record.getInt(0) != ZIP64_END_SIGNATURE || declaredSize !in 0..ZIP64_END_FIXED_SIZE + LONGEST_COMMENT || entries < 0) {
        throw ArchiveException(ArchiveFailure.CORRUPT)
    }
    return ZipDirectory(entries, record.getLong(48), end)
}

private fun RandomAccessFile.read(at: Long, count: Int): ByteBuffer {
    seek(at)
    return ByteBuffer.wrap(ByteArray(count).also(::readFully)).order(ByteOrder.LITTLE_ENDIAN)
}
