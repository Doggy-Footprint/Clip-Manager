package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.ui.ViewerState
import com.doggy.clip_manager.core.ui.rememberViewerState
import com.doggy.clip_manager.core.ui.rememberZoomState
import com.doggy.clip_manager.core.ui.zoomable

internal class LoadedPage(val name: String, val image: StillImage)

@Composable
internal fun ImagePage(shown: ShownImages, request: OpenRequest.Overlay, isCurrent: Boolean) {
    val resolver = LocalContext.current.contentResolver
    val state = rememberViewerState(request) {
        val image = shown.of(request)
        LoadedPage(image.name, decodeImage(resolver, image.uri))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (state) {
            ViewerState.Loading -> CircularProgressIndicator()
            is ViewerState.Failed -> Text(state.message)
            is ViewerState.Ready -> ZoomableImage(state.value, isCurrent)
        }
    }
}

@Composable
private fun ZoomableImage(page: LoadedPage, isCurrent: Boolean) {
    val zoom = rememberZoomState(page.image.bounds.size)
    LaunchedEffect(isCurrent) { if (!isCurrent) zoom.reset() }
    Image(
        bitmap = page.image.bitmap,
        contentDescription = page.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().zoomable(zoom),
    )
}
