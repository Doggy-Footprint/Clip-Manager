package com.doggy.clip_manager.feature.media_grid

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.ui.MediaThumbnailImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val FALLBACK_ICON_SHARE = 0.32f
private val ANIMATED_EXTENSIONS = setOf("gif", "webp")

internal fun interface AnimatedCoverLoader {
    suspend fun load(file: File, sizePx: Int): Drawable?
}

internal val LocalAnimatedCoverLoader = staticCompositionLocalOf<AnimatedCoverLoader> { FileAnimatedCoverLoader }

@Composable
internal fun CardImage(card: MediaCard, description: String, modifier: Modifier = Modifier) {
    val own: @Composable () -> Unit = { OwnThumbnail(card.entry, description, modifier) }
    val cover = card.coverPath
    if (cover == null) own() else CoverImage(File(cover), description, own, modifier)
}

@Composable
private fun CoverImage(file: File, description: String, fallback: @Composable () -> Unit, modifier: Modifier) {
    val loader = LocalAnimatedCoverLoader.current
    val sizePx = thumbnailPx()
    val animated by produceState<Drawable?>(null, file, loader, sizePx) {
        value = if (file.extension.lowercase() in ANIMATED_EXTENSIONS) loader.load(file, sizePx) else null
    }
    val drawable = animated
    if (drawable == null) {
        MediaThumbnailImage(file = file, contentDescription = description, fallback = fallback, modifier = modifier)
    } else {
        AnimatedImage(drawable, description, modifier)
    }
}

private object FileAnimatedCoverLoader : AnimatedCoverLoader {
    override suspend fun load(file: File, sizePx: Int): Drawable? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) withContext(Dispatchers.IO) { decode(file, sizePx) } else null

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decode(file: File, sizePx: Int): Drawable? = try {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.setTargetSampleSize((minOf(info.size.width, info.size.height) / sizePx).coerceAtLeast(1))
        } as? AnimatedImageDrawable
    } catch (_: IOException) {
        null
    }
}

@Composable
internal fun thumbnailPx(): Int = with(LocalDensity.current) { dimensionResource(R.dimen.feature_media_grid_thumbnail_size).roundToPx() }

@Composable
private fun OwnThumbnail(entry: MediaEntry, description: String, modifier: Modifier = Modifier) {
    val resolver = LocalContext.current.contentResolver
    val thumbnailPx = thumbnailPx()
    var thumbnail: Bitmap? by remember(entry.uri) { mutableStateOf(null) }
    LaunchedEffect(entry.uri, thumbnailPx) {
        thumbnail = withContext(Dispatchers.IO) {
            runCatching { loadThumbnail(resolver, Uri.parse(entry.uri), thumbnailPx) }.getOrNull()
        }
    }
    val bitmap = thumbnail
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        return
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = entry.kind.icon(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize(FALLBACK_ICON_SHARE),
        )
    }
}

internal fun MediaKind.icon(): ImageVector = when (this) {
    MediaKind.VIDEO -> ClipIcons.Video
    MediaKind.AUDIO -> ClipIcons.Audio
    MediaKind.IMAGE -> ClipIcons.Image
}
