package com.doggy.clip_manager.feature.media_grid

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

internal val SCROLLBAR_LINGER = 1_500.milliseconds

internal data class RowWindow(val columns: Int, val rows: Int, val firstRow: Float, val rowHeight: Float, val shownRows: Float) {
    private val lastTopRow: Float get() = (rows - shownRows).coerceAtLeast(0f)
    val shownFraction: Float get() = (shownRows / rows).coerceIn(0f, 1f)
    val position: Float get() = if (lastTopRow == 0f) 0f else (firstRow / lastTopRow).coerceIn(0f, 1f)

    fun placeAt(position: Float): Pair<Int, Int> {
        val row = lastTopRow * position
        return row.toInt() * columns to ((row - row.toInt()) * rowHeight).roundToInt()
    }
}

internal fun LazyGridLayoutInfo.rowWindow(): RowWindow? {
    val first = visibleItemsInfo.firstOrNull() ?: return null
    val last = visibleItemsInfo.last()
    val columns = visibleItemsInfo.maxOf { it.column } + 1
    val rowHeight = (last.offset.y + last.size.height + mainAxisItemSpacing - first.offset.y).toFloat() / (last.row - first.row + 1)
    if (rowHeight <= 0f) return null
    return RowWindow(
        columns = columns,
        rows = (totalItemsCount + columns - 1) / columns,
        firstRow = first.row - first.offset.y / rowHeight,
        rowHeight = rowHeight,
        shownRows = (viewportSize.height - beforeContentPadding - afterContentPadding + mainAxisItemSpacing) / rowHeight,
    )
}

@Composable
internal fun FastScrollbar(state: LazyGridState, modifier: Modifier = Modifier) {
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    var lingering by remember { mutableStateOf(false) }
    val moving = state.isScrollInProgress || dragPosition != null
    LaunchedEffect(moving) {
        if (moving) {
            lingering = true
        } else {
            delay(SCROLLBAR_LINGER)
            lingering = false
        }
    }
    val canScroll by remember(state) { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    AnimatedVisibility(lingering && canScroll, modifier = modifier.fillMaxHeight(), enter = fadeIn(), exit = fadeOut()) {
        val window by remember(state) { derivedStateOf { state.layoutInfo.rowWindow() } }
        val shown = window ?: return@AnimatedVisibility
        ScrollThumb(
            shown = shown,
            position = dragPosition ?: shown.position,
            onDrag = { change ->
                val position = ((dragPosition ?: shown.position) + change).coerceIn(0f, 1f)
                dragPosition = position
                val (index, offset) = shown.placeAt(position)
                if (position == 1f) state.requestScrollToItem(state.layoutInfo.totalItemsCount - 1) else state.requestScrollToItem(index, offset)
            },
            onDragEnd = { dragPosition = null },
        )
    }
}

@Composable
private fun ScrollThumb(shown: RowWindow, position: Float, onDrag: (Float) -> Unit, onDragEnd: () -> Unit) {
    val touchWidth = dimensionResource(R.dimen.feature_media_grid_touch_target)
    val description = stringResource(R.string.feature_media_grid_fast_scroll)
    BoxWithConstraints(Modifier.fillMaxHeight().width(touchWidth)) {
        val height = (maxHeight * shown.shownFraction).coerceAtLeast(touchWidth).coerceAtMost(maxHeight)
        val travel = with(LocalDensity.current) { (maxHeight - height).toPx() }
        Box(
            Modifier
                .offset { IntOffset(0, (travel * position).roundToInt()) }
                .size(touchWidth, height)
                .semantics { contentDescription = description }
                .draggable(
                    state = rememberDraggableState { delta -> if (travel > 0f) onDrag(delta / travel) },
                    orientation = Orientation.Vertical,
                    startDragImmediately = true,
                    onDragStarted = { onDrag(0f) },
                    onDragStopped = { onDragEnd() },
                ),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .padding(end = dimensionResource(R.dimen.feature_media_grid_scrollbar_margin))
                    .width(dimensionResource(R.dimen.feature_media_grid_scrollbar_width))
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}
