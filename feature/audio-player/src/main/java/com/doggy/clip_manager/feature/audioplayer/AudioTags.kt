package com.doggy.clip_manager.feature.audioplayer

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.MediaMetadata

private const val ARTWORK_MAX_PX = 1024

internal data class AudioTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val artwork: ImageBitmap? = null,
) {
    fun titleOr(fileName: String): String = title ?: fileName

    val byline: String? get() = listOfNotNull(artist, album).joinToString(" · ").ifEmpty { null }
}

internal fun audioTags(metadata: MediaMetadata): AudioTags = AudioTags(
    title = metadata.title.text(),
    artist = metadata.artist.text(),
    album = metadata.albumTitle.text(),
    artwork = metadata.artworkData?.let(::decodeArtwork),
)

internal fun artworkSampleSize(width: Int, height: Int, maxPx: Int = ARTWORK_MAX_PX): Int {
    var size = 1
    while (maxOf(width, height) / (size * 2) >= maxPx) size *= 2
    return size
}

private fun CharSequence?.text(): String? = this?.toString()?.trim()?.ifEmpty { null }

private fun decodeArtwork(bytes: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options = BitmapFactory.Options().apply { inSampleSize = artworkSampleSize(bounds.outWidth, bounds.outHeight) }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}
