package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AudioTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val artwork: ImageBitmap? = null,
) {
    fun titleOr(fileName: String): String = title ?: fileName

    val byline: String? get() = listOfNotNull(artist, album).joinToString(" · ").ifEmpty { null }
}

internal fun audioTags(metadata: MediaMetadata, artwork: ImageBitmap? = null): AudioTags = AudioTags(
    title = metadata.title.text(),
    artist = metadata.artist.text(),
    album = metadata.albumTitle.text(),
    artwork = artwork,
)

@Composable
internal fun rememberEmbeddedArtwork(metadata: MediaMetadata): ImageBitmap? = produceState<ImageBitmap?>(null, metadata.artworkData) {
    value = metadata.artworkData?.let { withContext(Dispatchers.Default) { decodeImage(it)?.asImageBitmap() } }
}.value

internal fun CharSequence?.text(): String? = this?.toString()?.trim()?.ifEmpty { null }
