package com.doggy.clip_manager.feature.imageviewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.doggy.clip_manager.core.ui.rememberZoomState
import com.doggy.clip_manager.core.ui.zoomable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ImageViewerPane(uri: String, modifier: Modifier = Modifier) {
    val resolver = LocalContext.current.contentResolver
    var bitmap: Bitmap? by remember(uri) { mutableStateOf(null) }
    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > MAX_VIEWER_PX || bounds.outHeight / sample > MAX_VIEWER_PX) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                resolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, options) }
            }.getOrNull()
        }
    }
    val image = bitmap
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (image != null) {
            val zoom = rememberZoomState(Size(image.width.toFloat(), image.height.toFloat()))
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().zoomable(zoom),
            )
        }
    }
}

private const val MAX_VIEWER_PX = 2048
