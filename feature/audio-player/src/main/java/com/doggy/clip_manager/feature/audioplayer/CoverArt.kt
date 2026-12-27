package com.doggy.clip_manager.feature.audioplayer

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.delay

internal const val COVER_SHOWN_MS = 10_000L

private val coverShape = RoundedCornerShape(percent = 9)

internal typealias LoadPicture = suspend (FileOperationSource) -> Bitmap?

private data class ShownCover(val image: ImageBitmap, val number: Int, val count: Int)

@Composable
internal fun CoverArt(
    covers: List<FileOperationSource>,
    embedded: ImageBitmap?,
    turning: Boolean,
    load: LoadPicture,
    modifier: Modifier = Modifier,
) {
    var chosen by remember(covers) { mutableStateOf<ShownCover?>(null) }
    LaunchedEffect(covers, turning) {
        var showing = chosen ?: covers.firstReadable(from = 0, load) ?: return@LaunchedEffect
        chosen = showing
        while (turning && covers.size > 1) {
            delay(COVER_SHOWN_MS)
            showing = covers.firstReadable(from = showing.number, load) ?: return@LaunchedEffect
            chosen = showing
        }
    }
    val shown = chosen ?: embedded?.let { ShownCover(it, number = 1, count = 1) }
    Crossfade(shown, modifier.clip(coverShape), label = "cover") { cover ->
        if (cover == null) NoCover() else Cover(cover)
    }
}

@Composable
private fun Cover(cover: ShownCover) {
    Image(
        cover.image,
        contentDescription = if (cover.count > 1) {
            stringResource(R.string.feature_audio_player_artwork_number, cover.number, cover.count)
        } else {
            stringResource(R.string.feature_audio_player_artwork)
        },
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun NoCover() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Icon(
            ClipIcons.Audio,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize(0.4f),
        )
    }
}

private suspend fun List<FileOperationSource>.firstReadable(from: Int, load: LoadPicture): ShownCover? {
    for (step in indices) {
        val index = (from + step) % size
        load(this[index])?.let { return ShownCover(it.asImageBitmap(), index + 1, size) }
    }
    return null
}
