package com.doggy.clip_manager.feature.audioplayer

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

internal suspend fun readAudioTags(path: String): AudioTags = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        if (retriever.open(path)) retriever.tags() else AudioTags()
    } finally {
        retriever.release()
    }
}

internal fun artworkSampleSize(width: Int, height: Int, maxPx: Int = ARTWORK_MAX_PX): Int {
    var size = 1
    while (maxOf(width, height) / (size * 2) >= maxPx) size *= 2
    return size
}

private fun MediaMetadataRetriever.open(path: String): Boolean = try {
    setDataSource(path)
    true
} catch (e: RuntimeException) {
    false
}

private fun MediaMetadataRetriever.tags(): AudioTags = AudioTags(
    title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
    artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
    album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM),
    artwork = embeddedPicture?.let(::decodeArtwork),
)

private fun MediaMetadataRetriever.text(key: Int): String? = extractMetadata(key)?.trim()?.ifEmpty { null }

private fun decodeArtwork(bytes: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options = BitmapFactory.Options().apply { inSampleSize = artworkSampleSize(bounds.outWidth, bounds.outHeight) }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}
