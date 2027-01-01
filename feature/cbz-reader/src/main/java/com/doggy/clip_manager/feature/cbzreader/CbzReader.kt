package com.doggy.clip_manager.feature.cbzreader

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.ui.ViewerCloseBar
import com.doggy.clip_manager.core.ui.rememberZoomState
import com.doggy.clip_manager.core.ui.zoomable
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

private const val LOG_TAG = "CbzReader"

private sealed interface CbzPageImage {
    data object Loading : CbzPageImage

    class Shown(val bitmap: Bitmap) : CbzPageImage

    data object Unreadable : CbzPageImage
}

private enum class BarState { OPENING, SHOWN, HIDDEN }

@Composable
internal fun CbzReader(
    title: String,
    pageCount: Int,
    loadPage: suspend (index: Int, maxSidePx: Int?) -> Bitmap?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    onPageChange: (Int) -> Unit = {},
    initialDirection: CbzDirection = CbzDirection.LeftToRight,
    onDirectionChange: (CbzDirection) -> Unit = {},
    fullscreen: Boolean = false,
    onFullscreenChange: ((Boolean) -> Unit)? = null,
) {
    var pageIndex by remember { mutableIntStateOf(initialPage) }
    var direction by remember { mutableStateOf(initialDirection) }
    var bar by remember { mutableStateOf(BarState.OPENING) }
    var previewOpen by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val stripHeightDp = 24.dp
    val stripHeightPx = with(density) { stripHeightDp.toPx() }
    val swipeThresholdPx = with(density) { 48.dp.toPx() }
    val bottomInsetPx = max(
        WindowInsets.systemGestures.getBottom(density),
        WindowInsets.navigationBars.getBottom(density),
    ).toFloat()
    val bottomInsetDp = with(density) { bottomInsetPx.toDp() }

    fun turnTo(page: Int) {
        if (page !in 0..<pageCount) return
        pageIndex = page
        if (bar == BarState.OPENING) bar = BarState.HIDDEN
    }

    var page by remember(pageIndex) { mutableStateOf<CbzPageImage>(CbzPageImage.Loading) }
    LaunchedEffect(pageIndex) {
        onPageChange(pageIndex)
        page = loadOrNull(loadPage, pageIndex, maxSidePx = null)?.let(CbzPageImage::Shown) ?: CbzPageImage.Unreadable
    }
    val bitmap = (page as? CbzPageImage.Shown)?.bitmap
    val zoom = key(pageIndex) { rememberZoomState(bitmap?.let { Size(it.width.toFloat(), it.height.toFloat()) } ?: Size.Zero) }

    val onPress = rememberUpdatedState<(CbzPress) -> Unit> { press ->
        if (previewOpen) {
            if (press is CbzPress.Tap) previewOpen = false
        } else {
            when (cbzCommand(press, zoom.isZoomed, swipeThresholdPx, direction)) {
                CbzCommand.Previous -> turnTo(pageIndex - 1)
                CbzCommand.Next -> turnTo(pageIndex + 1)
                CbzCommand.ToggleBar -> bar = if (bar == BarState.HIDDEN) BarState.SHOWN else BarState.HIDDEN
                CbzCommand.OpenPreview -> previewOpen = true
                null -> Unit
            }
        }
    }

    val turnsPage = rememberUpdatedState<(CbzTapZone) -> Boolean> { zone ->
        !previewOpen && cbzCommand(CbzPress.Tap(zone), zoom.isZoomed, swipeThresholdPx, direction).let { it == CbzCommand.Previous || it == CbzCommand.Next }
    }

    Box(modifier.fillMaxSize().testTag("cbz_reader")) {
        Box(Modifier.fillMaxSize().cbzPresses(stripHeightPx, bottomInsetPx, { turnsPage.value(it) }) { onPress.value(it) }) {
            bitmap?.let {
                Image(
                    it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().zoomable(zoom),
                )
            }
            if (page == CbzPageImage.Unreadable) {
                Text(stringResource(R.string.feature_cbz_reader_page_unreadable), modifier = Modifier.align(Alignment.Center))
            }
        }

        if (bar != BarState.HIDDEN) {
            ViewerCloseBar(
                title = title,
                onClose = onClose,
                contentColor = Color.White,
                actions = {
                    BarButton(Icons.Rounded.ViewCarousel, stringResource(R.string.feature_cbz_reader_pages)) { previewOpen = true }
                    DirectionToggle(direction) {
                        direction = it
                        onDirectionChange(it)
                    }
                    if (onFullscreenChange != null) {
                        BarButton(
                            if (fullscreen) ClipIcons.FullscreenExit else ClipIcons.Fullscreen,
                            stringResource(if (fullscreen) R.string.feature_cbz_reader_exit_fullscreen else R.string.feature_cbz_reader_fullscreen),
                        ) { onFullscreenChange(!fullscreen) }
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = BAR_ALPHA))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(TOP_BAR_HEIGHT)
                    .testTag("cbz_top_bar"),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInsetDp)
                    .fillMaxWidth()
                    .height(stripHeightDp)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .testTag("cbz_preview_strip_shade"),
            )
        }

        Box(
            Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = TOP_BAR_HEIGHT)
                .padding(8.dp)
                .background(Color.Gray, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("cbz_page_badge"),
        ) {
            Text("${pageIndex + 1}/$pageCount", color = Color.White)
        }

        if (previewOpen) {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = pageIndex)
            val thumbMaxPx = with(density) { 96.dp.roundToPx() }
            LazyRow(
                state = listState,
                reverseLayout = direction == CbzDirection.RightToLeft,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInsetDp)
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(Color.Black.copy(alpha = 0.7f))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .testTag("cbz_preview"),
            ) {
                items(pageCount) { i ->
                    var thumb by remember(i) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(i) {
                        thumb = loadOrNull(loadPage, i, thumbMaxPx)
                    }
                    Box(
                        Modifier
                            .height(96.dp)
                            .widthIn(min = 48.dp)
                            .clickable {
                                pageIndex = i
                                previewOpen = false
                            }
                            .testTag("cbz_thumb_$i"),
                    ) {
                        thumb?.let {
                            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.height(96.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
private fun DirectionToggle(direction: CbzDirection, onChange: (CbzDirection) -> Unit) {
    IconToggleButton(
        checked = direction == CbzDirection.RightToLeft,
        onCheckedChange = { onChange(if (it) CbzDirection.RightToLeft else CbzDirection.LeftToRight) },
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = Color.White.copy(alpha = 0.6f),
            checkedContentColor = Color.White,
            checkedContainerColor = Color.White.copy(alpha = 0.2f),
        ),
    ) {
        Icon(Icons.Rounded.SwapHoriz, contentDescription = stringResource(R.string.feature_cbz_reader_right_to_left))
    }
}

private const val BAR_ALPHA = 0.85f
private val TOP_BAR_HEIGHT = 48.dp

private suspend fun loadOrNull(loadPage: suspend (Int, Int?) -> Bitmap?, index: Int, maxSidePx: Int?): Bitmap? = try {
    loadPage(index, maxSidePx)
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Log.w(LOG_TAG, "could not show page $index", e)
    null
}
