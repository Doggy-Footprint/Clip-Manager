package com.doggy.clip_manager.feature.imageviewer

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val START_OF_IMAGE = 0xFFD8
private const val MARKER = 0xFF
private const val APP0 = 0xE0
private const val APP1 = 0xE1
private const val START_OF_SCAN = 0xDA
private const val LONGEST_SEGMENT = 0xFFFF
private const val LENGTH_BYTES = 2

private val EXIF_ID = "Exif\u0000\u0000".toByteArray()
private val NO_TAGS = byteArrayOf(0x4D, 0x4D, 0, 42, 0, 0, 0, 8, 0, 0, 0, 0, 0, 0)

private const val TIFF_HEADER_BYTES = 8
private const val DIRECTORY_POINTER = 4
private const val COUNT_BYTES = 2
private const val ENTRY_BYTES = 12
private const val POINTER_BYTES = 4
private const val ORIENTATION_TAG = 0x0112
private const val SHORT_TYPE: Short = 3

internal fun File.isJpeg(): Boolean = try {
    RandomAccessFile(this, "r").use { it.readUnsignedShort() == START_OF_IMAGE && it.readUnsignedByte() == MARKER }
} catch (_: IOException) {
    false
}

internal class RetaggedStart(private val bytes: ByteArray, private val replaces: Long) {
    fun followedByTheRestOf(photo: File): InputStream {
        val rest = photo.inputStream()
        rest.channel.position(replaces)
        return SequenceInputStream(ByteArrayInputStream(bytes), rest)
    }
}

internal fun retaggedStart(photo: File, orientation: Orientation): RetaggedStart = RandomAccessFile(photo, "r").use { jpeg ->
    val tags = jpeg.findTags()
    val before = ByteArray(tags.start)
    jpeg.seek(0)
    jpeg.readFully(before)
    RetaggedStart(before + segmentOf(tags.tiff.orientedAs(orientation)), tags.end.toLong())
}

private class TagSegment(val start: Int, val end: Int, val tiff: ByteArray)

private fun RandomAccessFile.findTags(): TagSegment {
    if (readUnsignedShort() != START_OF_IMAGE) throw IOException("not a JPEG")
    var placeForTags = filePointer.toInt()
    while (true) {
        val marker = nextMarker()
        if (marker == START_OF_SCAN) return TagSegment(placeForTags, placeForTags, NO_TAGS)
        val start = filePointer.toInt() - 2
        val length = readUnsignedShort()
        if (length < LENGTH_BYTES) throw IOException("JPEG segment without a length")
        val end = start + 2 + length
        if (marker == APP1) {
            val body = ByteArray(length - LENGTH_BYTES).also(::readFully)
            if (body.startsWith(EXIF_ID)) return TagSegment(start, end, body.copyOfRange(EXIF_ID.size, body.size))
        }
        if (marker == APP0 && start == placeForTags) placeForTags = end
        seek(end.toLong())
    }
}

private fun RandomAccessFile.nextMarker(): Int {
    if (readUnsignedByte() != MARKER) throw IOException("JPEG marker expected")
    var marker = readUnsignedByte()
    while (marker == MARKER) marker = readUnsignedByte()
    return marker
}

private fun ByteArray.startsWith(start: ByteArray): Boolean = size >= start.size && start.indices.all { this[it] == start[it] }

private fun segmentOf(tiff: ByteArray): ByteArray {
    val length = LENGTH_BYTES + EXIF_ID.size + tiff.size
    if (length > LONGEST_SEGMENT) throw IOException("no room for an orientation in the EXIF segment")
    return byteArrayOf(MARKER.toByte(), APP1.toByte(), (length shr 8).toByte(), length.toByte()) + EXIF_ID + tiff
}

private fun ByteArray.orientedAs(orientation: Orientation): ByteArray {
    val tiff = ByteBuffer.wrap(this).order(byteOrder())
    val directory = tiff.getInt(DIRECTORY_POINTER)
    if (directory !in TIFF_HEADER_BYTES..size - COUNT_BYTES) throw IOException("EXIF directory outside its segment")
    val count = tiff.getShort(directory).toInt() and 0xFFFF
    val first = directory + COUNT_BYTES
    val end = first + count * ENTRY_BYTES
    if (end + POINTER_BYTES > size) throw IOException("EXIF directory cut off")
    fun tagAt(entry: Int) = tiff.getShort(entry).toInt() and 0xFFFF
    val entries = first until end step ENTRY_BYTES
    val orientationEntry = entryOf(orientation, tiff.order())
    entries.firstOrNull { tagAt(it) == ORIENTATION_TAG }?.let { own -> return copyOf().also { orientationEntry.copyInto(it, own) } }

    val place = entries.firstOrNull { tagAt(it) > ORIENTATION_TAG } ?: end
    val padding = size % 2
    return ByteBuffer.allocate(size + padding + COUNT_BYTES + (count + 1) * ENTRY_BYTES + POINTER_BYTES).order(tiff.order())
        .put(this).put(ByteArray(padding))
        .putShort((count + 1).toShort())
        .put(this, first, place - first).put(orientationEntry).put(this, place, end - place)
        .put(this, end, POINTER_BYTES)
        .putInt(DIRECTORY_POINTER, size + padding)
        .array()
}

private fun ByteArray.byteOrder(): ByteOrder = when {
    size < TIFF_HEADER_BYTES -> throw IOException("EXIF segment cut off")
    this[0] == 'I'.code.toByte() && this[1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
    this[0] == 'M'.code.toByte() && this[1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
    else -> throw IOException("EXIF segment without a byte order")
}

private fun entryOf(orientation: Orientation, order: ByteOrder): ByteArray =
    ByteBuffer.allocate(ENTRY_BYTES).order(order)
        .putShort(ORIENTATION_TAG.toShort())
        .putShort(SHORT_TYPE)
        .putInt(1)
        .putShort(orientation.exif.toShort())
        .array()
