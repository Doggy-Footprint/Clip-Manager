package com.doggy.clip_manager.core.ui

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

internal data class ShownRow(val index: Int, val top: Int, val height: Int) {
    fun partAbove(edge: Int): Float = if (height == 0) 0f else ((edge - top).toFloat() / height).coerceIn(0f, 1f)
}

internal data class RowWindow(
    val columns: Int,
    val emptySlots: Int,
    val rows: Int,
    val rowsAbove: Float,
    val rowsBelow: Float,
    val shownRows: List<ShownRow>,
) {
    private val travel: Float get() = rowsAbove + rowsBelow
    val shownFraction: Float get() = (1f - travel / rows).coerceIn(0f, 1f)
    val position: Float get() = if (travel == 0f) 0f else rowsAbove / travel

    fun placeAt(position: Float): Pair<Int, Int> {
        val place = travel * position
        val row = place.toInt()
        val height = (shownRows.firstOrNull { it.index == row } ?: shownRows.last()).height
        return (row * columns - emptySlots).coerceAtLeast(0) to ((place - row) * height).roundToInt()
    }
}

internal fun LazyGridLayoutInfo.rowWindow(): RowWindow? {
    val last = visibleItemsInfo.lastOrNull() ?: return null
    val shownRows = visibleItemsInfo.groupBy { it.row }.map { (row, items) -> ShownRow(row, items.first().offset.y, items.maxOf { it.size.height }) }
    val emptySlots = last.row * maxSpan + last.column + last.span - 1 - last.index
    val rows = (totalItemsCount + emptySlots + maxSpan - 1) / maxSpan
    val end = viewportEndOffset - afterContentPadding
    return RowWindow(
        columns = maxSpan,
        emptySlots = emptySlots,
        rows = rows,
        rowsAbove = shownRows.first().index + shownRows.sumOf { it.partAbove(edge = 0).toDouble() }.toFloat(),
        rowsBelow = rows - 1 - last.row + shownRows.sumOf { 1.0 - it.partAbove(end) }.toFloat(),
        shownRows = shownRows,
    )
}

@Composable
fun FastScrollbar(state: LazyGridState, modifier: Modifier = Modifier) {
    var dragPosition by remember(state) { mutableStateOf<Float?>(null) }
    var lingering by remember(state) { mutableStateOf(false) }
    val moving = state.isScrollInProgress || dragPosition != null
    LaunchedEffect(state, moving) {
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
    val touchWidth = dimensionResource(R.dimen.core_ui_scrollbar_touch_target)
    val description = stringResource(R.string.core_ui_fast_scroll)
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
                    .padding(end = dimensionResource(R.dimen.core_ui_scrollbar_margin))
                    .width(dimensionResource(R.dimen.core_ui_scrollbar_width))
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}
