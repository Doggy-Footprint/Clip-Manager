package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

internal data class ImageBounds(val width: Int, val height: Int, val mime: String?) {
    val size: Size get() = Size(width.toFloat(), height.toFloat())
}

internal sealed interface DecodedImage {
    val bounds: ImageBounds
    val orientation: Orientation
}

internal class StillImage(val bitmap: ImageBitmap, val sample: Int, override val bounds: ImageBounds, override val orientation: Orientation) : DecodedImage

internal class AnimatedImage(val drawable: Drawable, override val bounds: ImageBounds) : DecodedImage {
    override val orientation = Orientation.NORMAL
}

internal fun decodeImage(resolver: ContentResolver, uri: String): DecodedImage {
    val bounds = readBounds(resolver, uri)
    val animated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && bounds.mime in ANIMATABLE_MIMES) decodeAnimated(resolver, uri, bounds) else null
    return animated ?: decodeStill(resolver, uri, bounds)
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeAnimated(resolver: ContentResolver, uri: String, bounds: ImageBounds): AnimatedImage? {
    val sample = fitSample(bounds.width, bounds.height)
    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(resolver, Uri.parse(uri))) { decoder, _, _ ->
        decoder.setTargetSize(bounds.width / sample, bounds.height / sample)
    }
    return (drawable as? AnimatedImageDrawable)?.let { AnimatedImage(it, bounds) }
}

private fun decodeStill(resolver: ContentResolver, uri: String, bounds: ImageBounds): StillImage {
    val sample = fitSample(bounds.width, bounds.height)
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.read(uri) { BitmapFactory.decodeStream(it, null, options) } ?: throw UndecodableImage(uri)
    return StillImage(bitmap.asImageBitmap(), sample, bounds, resolver.exif(uri)?.orientation() ?: Orientation.NORMAL)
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

internal fun ContentResolver.exif(uri: String): ExifInterface? = try {
    read(uri) { ExifInterface(it) }
} catch (e: IOException) {
    null
}

internal fun ExifInterface.orientation(): Orientation? =
    Orientation.fromExif(getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED))

internal inline fun <T> ContentResolver.read(uri: String, block: (InputStream) -> T): T =
    (openInputStream(Uri.parse(uri)) ?: throw FileNotFoundException(uri)).use(block)

internal class UndecodableImage(uri: String) : IllegalStateException("이미지를 열 수 없습니다: ${Uri.parse(uri).lastPathSegment}")

private const val MAX_FIT_PX = 2048
private val ANIMATABLE_MIMES = setOf("image/gif", "image/webp")
