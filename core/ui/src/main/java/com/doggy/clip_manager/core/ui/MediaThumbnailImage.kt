package com.doggy.clip_manager.core.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import kotlinx.coroutines.CancellationException
import java.io.File

/** Shows [fallback] while loading and whenever [loader] yields no bitmap or throws. */
@Composable
fun MediaThumbnailImage(
    file: File,
    contentDescription: String?,
    fallback: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    loader: ThumbnailLoader = LocalThumbnailLoader.current,
) {
    val sizePx = with(LocalDensity.current) { dimensionResource(R.dimen.core_ui_thumbnail_decode_size).roundToPx() }
    var thumbnail: Bitmap? by remember(file.path) { mutableStateOf(null) }
    LaunchedEffect(file.path, sizePx, loader) {
        thumbnail = try {
            loader.load(file, sizePx)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val bitmap = thumbnail
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        fallback()
    }
}
