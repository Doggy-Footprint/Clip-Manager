package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.FileNotFoundException
import java.io.InputStream

internal data class ImageBounds(val width: Int, val height: Int, val mime: String?) {
    val size: Size get() = Size(width.toFloat(), height.toFloat())
}

internal class StillImage(val bitmap: ImageBitmap, val sample: Int, val bounds: ImageBounds)

internal fun decodeImage(resolver: ContentResolver, uri: String): StillImage {
    val bounds = readBounds(resolver, uri)
    val sample = fitSample(bounds.width, bounds.height)
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.read(uri) { BitmapFactory.decodeStream(it, null, options) } ?: throw UndecodableImage(uri)
    return StillImage(bitmap.asImageBitmap(), sample, bounds)
}

internal fun readBounds(resolver: ContentResolver, uri: String): ImageBounds {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.read(uri) { BitmapFactory.decodeStream(it, null, options) }
    if (options.outWidth <= 0 || options.outHeight <= 0) throw UndecodableImage(uri)
    return ImageBounds(options.outWidth, options.outHeight, options.outMimeType)
}

internal fun fitSample(width: Int, height: Int): Int {
    var sample = 1
    while (width / sample > MAX_FIT_PX || height / sample > MAX_FIT_PX) sample *= 2
    return sample
}

internal inline fun <T> ContentResolver.read(uri: String, block: (InputStream) -> T): T =
    (openInputStream(Uri.parse(uri)) ?: throw FileNotFoundException(uri)).use(block)

internal class UndecodableImage(uri: String) : IllegalStateException("이미지를 열 수 없습니다: ${Uri.parse(uri).lastPathSegment}")

private const val MAX_FIT_PX = 2048
