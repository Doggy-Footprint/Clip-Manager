package com.doggy.clip_manager.feature.imageviewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal const val PHOTO_TAKEN_AT = "2024:05:01 18:30:00"
internal const val PHOTO_MAKE = "Samsung"
internal const val PHOTO_MODEL = "SM-G996N"
internal const val PHOTO_LENS = "S21+ rear 5.4mm f/1.8"
internal const val PHOTO_LATITUDE = 33.5
internal const val PHOTO_LONGITUDE = 126.25
internal val PHOTO_MAKER_NOTE = ByteArray(40) { (it * 7).toByte() }

private const val ASCII = 2
private const val SHORT = 3
private const val LONG = 4
private const val RATIONAL = 5
private const val UNDEFINED = 7

private const val HEADER_BYTES = 8
private const val INLINE_BYTES = 4

private class Field(val tag: Int, val type: Int, val count: Int, val data: ByteArray)

internal fun plainJpeg(width: Int = 200, height: Int = 100): ByteArray {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(Color.rgb(230, 20, 20))
        drawRect(width / 2f, 0f, width.toFloat(), height / 2f, Paint().apply { color = Color.rgb(20, 20, 230) })
        drawRect(0f, height / 2f, width / 2f, height.toFloat(), Paint().apply { color = Color.rgb(20, 200, 20) })
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
}

internal fun ByteArray.endOfJfif(): Int = 4 + (((this[4].toInt() and 0xFF) shl 8) or (this[5].toInt() and 0xFF))

internal fun ByteArray.withExif(tiff: ByteArray): ByteArray {
    val body = "Exif\u0000\u0000".toByteArray() + tiff
    val length = body.size + 2
    val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + body
    return copyOfRange(0, endOfJfif()) + segment + copyOfRange(endOfJfif(), size)
}

internal fun cameraTiff(order: ByteOrder, orientations: List<Int>): ByteArray = TiffBuilder(order).build(orientations)

internal fun cameraPhoto(orientation: Int?, order: ByteOrder = ByteOrder.LITTLE_ENDIAN): ByteArray =
    plainJpeg().withExif(cameraTiff(order, listOfNotNull(orientation)))

private class TiffBuilder(private val order: ByteOrder) {
    fun build(orientations: List<Int>): ByteArray {
        val camera = listOf(
            ascii(0x9003, PHOTO_TAKEN_AT),
            undefined(0x927C, PHOTO_MAKER_NOTE),
            ascii(0xA434, PHOTO_LENS),
        )
        val place = listOf(
            ascii(0x0001, "N"),
            degrees(0x0002, PHOTO_LATITUDE),
            ascii(0x0003, "E"),
            degrees(0x0004, PHOTO_LONGITUDE),
        )
        fun main(cameraAt: Int, placeAt: Int) = listOf(ascii(0x010F, PHOTO_MAKE), ascii(0x0110, PHOTO_MODEL)) +
            orientations.map { short(0x0112, it) } +
            listOf(ascii(0x0132, PHOTO_TAKEN_AT), long(0x8769, cameraAt), long(0x8825, placeAt))

        val cameraAt = HEADER_BYTES + directory(HEADER_BYTES, main(0, 0)).size
        val placeAt = cameraAt + directory(cameraAt, camera).size
        val header = bytes(HEADER_BYTES) {
            put(if (order == ByteOrder.LITTLE_ENDIAN) "II".toByteArray() else "MM".toByteArray())
            putShort(42)
            putInt(HEADER_BYTES)
        }
        return header + directory(HEADER_BYTES, main(cameraAt, placeAt)) + directory(cameraAt, camera) + directory(placeAt, place)
    }

    private fun directory(at: Int, fields: List<Field>): ByteArray {
        val entryBytes = 2 + fields.size * 12 + 4
        val values = ByteArrayOutputStream()
        val entries = bytes(entryBytes) {
            putShort(fields.size.toShort())
            for (field in fields) {
                putShort(field.tag.toShort())
                putShort(field.type.toShort())
                putInt(field.count)
                if (field.data.size <= INLINE_BYTES) {
                    put(field.data.copyOf(INLINE_BYTES))
                } else {
                    putInt(at + entryBytes + values.size())
                    values.write(field.data)
                    if (field.data.size % 2 == 1) values.write(0)
                }
            }
        }
        return entries + values.toByteArray()
    }

    private fun ascii(tag: Int, text: String) = Field(tag, ASCII, text.length + 1, "$text\u0000".toByteArray())

    private fun undefined(tag: Int, data: ByteArray) = Field(tag, UNDEFINED, data.size, data)

    private fun short(tag: Int, value: Int) = Field(tag, SHORT, 1, bytes(2) { putShort(value.toShort()) })

    private fun long(tag: Int, value: Int) = Field(tag, LONG, 1, bytes(4) { putInt(value) })

    private fun degrees(tag: Int, value: Double) = Field(
        tag, RATIONAL, 3,
        bytes(24) {
            val minutes = ((value - value.toInt()) * 60).toInt()
            for (part in listOf(value.toInt(), minutes, 0)) putInt(part).putInt(1)
        },
    )

    private fun bytes(size: Int, fill: ByteBuffer.() -> Unit): ByteArray = ByteBuffer.allocate(size).order(order).apply(fill).array()
}
