package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.ui.ViewerState
import com.doggy.clip_manager.core.ui.rememberViewerState
import com.doggy.clip_manager.core.ui.rememberZoomState
import com.doggy.clip_manager.core.ui.zoomable

internal class LoadedPage(val name: String, val uri: String, val image: DecodedImage)

@Composable
internal fun ImagePage(shown: ShownImages, request: OpenRequest.Overlay, isCurrent: Boolean) {
    val resolver = LocalContext.current.contentResolver
    val state = rememberViewerState(request) {
        val image = shown.of(request)
        LoadedPage(image.name, image.uri, decodeImage(resolver, image.uri))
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
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val zoomed = Modifier.fillMaxSize().onSizeChanged { viewport = it }.zoomable(zoom)
    when (val image = page.image) {
        is StillImage -> {
            val tile by rememberDetailTile(page.uri, image, zoom, viewport, enabled = isCurrent)
            Image(
                bitmap = image.bitmap,
                contentDescription = page.name,
                contentScale = ContentScale.Fit,
                modifier = zoomed.drawWithContent {
                    drawContent()
                    tile?.let { drawTile(it, image.bitmap) }
                },
            )
        }
        is AnimatedImage -> Box(
            zoomed.animatedDrawable(image.drawable).semantics {
                contentDescription = page.name
                role = Role.Image
            },
        )
    }
}
