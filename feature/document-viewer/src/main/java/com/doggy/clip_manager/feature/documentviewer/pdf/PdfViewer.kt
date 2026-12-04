package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.feature.documentviewer.R
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PAGE_GAP = 8.dp
private const val TILE_SETTLE_MILLIS = 150L

private sealed interface PdfOpening {
    data object Opening : PdfOpening

    data class Ready(val info: PdfInfo) : PdfOpening

    data class Failed(val message: Int) : PdfOpening
}

@Composable
internal fun PdfViewer(session: PdfSession, modifier: Modifier = Modifier) {
    val opening by produceState<PdfOpening>(PdfOpening.Opening, session) {
        try {
            value = PdfOpening.Ready(session.open())
            awaitCancellation()
        } catch (e: IOException) {
            value = PdfOpening.Failed(R.string.feature_document_viewer_pdf_failed)
        } catch (e: SecurityException) {
            value = PdfOpening.Failed(R.string.feature_document_viewer_pdf_protected)
        } finally {
            withContext(NonCancellable) { session.close() }
        }
    }
    Box(modifier.fillMaxSize()) {
        when (val state = opening) {
            PdfOpening.Opening -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is PdfOpening.Failed -> Text(stringResource(state.message), modifier = Modifier.align(Alignment.Center))
            is PdfOpening.Ready -> {
                val list = rememberLazyListState()
                val scope = rememberCoroutineScope()
                PdfPages(remember(state, list) { PdfPagesState(session, state.info, list, scope) })
            }
        }
    }
}

@Composable
private fun PdfPages(state: PdfPagesState) {
    val scope = rememberCoroutineScope()
    var jumping by rememberSaveable { mutableStateOf(false) }
    val pageCount = state.info.pageCount
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clipToBounds()
            .zoomAndPan(state.zoom),
    ) {
        val gapPx = with(LocalDensity.current) { PAGE_GAP.roundToPx() }
        val geometry = PageGeometry(leftPx = gapPx.toFloat(), widthPx = (constraints.maxWidth - gapPx * 2).coerceAtLeast(1))
        val viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val frame = ZoomFrame(viewport, fitPageScale(viewport.height, geometry.widthPx / state.tallestPage.aspectRatio + gapPx * 2))
        SideEffect { state.zoom.onFrameChanged(frame) }
        val renderWidthPx = geometry.widthPx.coerceAtMost(MAX_BASE_WIDTH_PX)
        LaunchedEffect(state, geometry) {
            snapshotFlow { state.tileTrigger(geometry) }.collectLatest {
                delay(TILE_SETTLE_MILLIS)
                state.refreshTiles(geometry)
            }
        }
        LazyColumn(
            state = state.list,
            contentPadding = PaddingValues(PAGE_GAP),
            verticalArrangement = Arrangement.spacedBy(PAGE_GAP),
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .tallEnoughToFillTheScreenAt { state.zoom.zoom.scale }
                .graphicsLayer {
                    val transform = state.zoom.zoom
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = transform.scale
                    scaleY = transform.scale
                    translationX = transform.offset.x
                    translationY = transform.offset.y
                },
        ) {
            items(count = pageCount, key = { it }) { page ->
                PdfPage(state, page, renderWidthPx)
            }
        }
        if (pageCount > 0) {
            PageIndicator(
                page = state.currentPage,
                pageCount = pageCount,
                onClick = { jumping = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    if (jumping) {
        JumpToPageDialog(
            pageCount = pageCount,
            onJump = { page ->
                jumping = false
                scope.launch { state.jumpTo(page) }
            },
            onDismiss = { jumping = false },
        )
    }
}

private fun Modifier.tallEnoughToFillTheScreenAt(scale: () -> Float): Modifier = layout { measurable, constraints ->
    val height = ceil(constraints.maxHeight / scale().coerceAtMost(FIT_WIDTH_ZOOM)).toInt()
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}

@Composable
private fun PdfPage(state: PdfPagesState, page: Int, renderWidthPx: Int) {
    DisposableEffect(state, page) {
        state.bitmaps.pin(page)
        onDispose { state.bitmaps.unpin(page) }
    }
    LaunchedEffect(state, page, renderWidthPx) { state.renderBase(page, renderWidthPx) }
    val description = stringResource(R.string.feature_document_viewer_page, page + 1)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(state.sizeOf(page).aspectRatio)
            .background(Color.White)
            .semantics { contentDescription = description },
    ) {
        state.bitmaps[page]?.let { bitmap ->
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (page in state.unreadable) {
            Text(
                stringResource(R.string.feature_document_viewer_page_unreadable),
                color = Color.DarkGray,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val tile = state.tiles[page]
            if (tile != null && tile.scale == state.zoom.zoom.scale) {
                drawImage(
                    image = tile.image,
                    dstOffset = IntOffset((tile.region.left * size.width).roundToInt(), (tile.region.top * size.height).roundToInt()),
                    dstSize = IntSize((tile.region.width * size.width).roundToInt(), (tile.region.height * size.height).roundToInt()),
                )
            }
        }
    }
}
