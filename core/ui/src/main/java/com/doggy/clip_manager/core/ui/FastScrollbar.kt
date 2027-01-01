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

internal data class ShownRow(val firstItem: Int, val items: Int, val top: Int, val height: Int) {
    val nextItem: Int get() = firstItem + items

    fun partAbove(edge: Int): Float = if (height == 0) 0f else ((edge - top).toFloat() / height).coerceIn(0f, 1f)
}

internal data class ScrollWindow(
    val totalItems: Int,
    val columns: Int,
    val itemsAbove: Float,
    val itemsBelow: Float,
    val shownRows: List<ShownRow>,
) {
    private val travel: Float get() = itemsAbove + itemsBelow
    val shownFraction: Float get() = (1f - travel / totalItems).coerceIn(0f, 1f)
    val position: Float get() = if (travel == 0f) 0f else itemsAbove / travel

    fun placeAt(position: Float): Pair<Int, Int> {
        val place = travel * position
        val item = place.toInt()
        val row = shownRows.firstOrNull { item in it.firstItem..<it.nextItem } ?: likelyRowOf(item)
        return row.firstItem to ((place - row.firstItem) / row.items * row.height).roundToInt()
    }

    private fun likelyRowOf(item: Int): ShownRow {
        val fullest = shownRows.asReversed().maxBy { it.items }
        val start = (item - (item - shownRows.last().nextItem).mod(columns)).coerceAtLeast(0)
        return fullest.copy(firstItem = start, items = columns)
    }
}

internal fun LazyGridLayoutInfo.scrollWindow(): ScrollWindow? {
    val last = visibleItemsInfo.lastOrNull() ?: return null
    val shownRows = visibleItemsInfo.groupBy { it.row }.values.map { items ->
        ShownRow(items.first().index, items.size, items.first().offset.y, items.maxOf { it.size.height })
    }
    val end = viewportEndOffset - afterContentPadding
    return ScrollWindow(
        totalItems = totalItemsCount,
        columns = maxSpan,
        itemsAbove = shownRows.first().firstItem + shownRows.sumOf { it.items * it.partAbove(edge = 0).toDouble() }.toFloat(),
        itemsBelow = totalItemsCount - 1 - last.index + shownRows.sumOf { it.items * (1.0 - it.partAbove(end)) }.toFloat(),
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
        val window by remember(state) { derivedStateOf { state.layoutInfo.scrollWindow() } }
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
private fun ScrollThumb(shown: ScrollWindow, position: Float, onDrag: (Float) -> Unit, onDragEnd: () -> Unit) {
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
