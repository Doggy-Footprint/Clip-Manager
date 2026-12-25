package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal const val COVER_SHOWN_MS = 10_000L

private data class ShownCover(val image: ImageBitmap, val number: Int, val count: Int)

@Composable
internal fun CoverArt(covers: List<File>, embedded: ImageBitmap?, turning: Boolean, modifier: Modifier = Modifier) {
    var index by remember(covers) { mutableIntStateOf(0) }
    LaunchedEffect(covers, turning) {
        while (turning && covers.size > 1) {
            delay(COVER_SHOWN_MS)
            index = (index + 1) % covers.size
        }
    }
    val chosen by produceState<ShownCover?>(null, covers, index) {
        value = covers.getOrNull(index)?.let { file -> loadImage(file)?.let { ShownCover(it, index + 1, covers.size) } }
    }
    val shown = chosen ?: embedded?.let { ShownCover(it, number = 1, count = 1) }
    Crossfade(shown, modifier.clip(MaterialTheme.shapes.large), label = "cover") { cover ->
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

private suspend fun loadImage(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        decodeImage(file.readBytes())?.asImageBitmap()
    } catch (_: IOException) {
        null
    }
}
