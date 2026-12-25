package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import java.nio.ByteBuffer

private const val IMAGE_MAX_PX = 1024

internal fun imageSampleSize(width: Int, height: Int, maxPx: Int = IMAGE_MAX_PX): Int {
    var size = 1
    while (maxOf(width, height) / (size * 2) >= maxPx) size *= 2
    return size
}

internal fun decodeImage(bytes: ByteArray): Bitmap? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeUpright(bytes) else decodeAsStored(bytes)

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeUpright(bytes: ByteArray): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(imageSampleSize(info.size.width, info.size.height))
    }
} catch (_: IOException) {
    null
}

private fun decodeAsStored(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options = BitmapFactory.Options().apply { inSampleSize = imageSampleSize(bounds.outWidth, bounds.outHeight) }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
