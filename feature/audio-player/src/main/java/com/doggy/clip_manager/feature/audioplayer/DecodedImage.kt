package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import java.nio.ByteBuffer

internal const val IMAGE_MAX_PX = 1024
private const val MOST_PIXELS = 200_000_000L

internal fun imageSampleSize(width: Int, height: Int, maxPx: Int = IMAGE_MAX_PX): Int {
    var size = 1
    while (maxOf(width, height) / (size * 2) >= maxPx) size *= 2
    return size
}

internal fun decodeImage(bytes: ByteArray, maxPx: Int = IMAGE_MAX_PX): Bitmap? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeUpright(bytes, maxPx) else decodeAsStored(bytes, maxPx)

private fun fitsInMemory(width: Int, height: Int) = width.toLong() * height <= MOST_PIXELS

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeUpright(bytes: ByteArray, maxPx: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        if (!fitsInMemory(info.size.width, info.size.height)) throw IOException("the picture is ${info.size}")
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(imageSampleSize(info.size.width, info.size.height, maxPx))
    }
} catch (_: IOException) {
    null
}

private fun decodeAsStored(bytes: ByteArray, maxPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (!fitsInMemory(bounds.outWidth, bounds.outHeight)) return null
    val options = BitmapFactory.Options().apply { inSampleSize = imageSampleSize(bounds.outWidth, bounds.outHeight, maxPx) }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
