package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal const val SUBTITLE_LINES_TAG = "subtitleLines"
internal const val RETURN_TO_CURRENT_MS = 3_000L

internal enum class LineRows(val leastHeight: Dp, val currentMaxLines: Int, val otherMaxLines: Int) {
    ROOMY(leastHeight = 48.dp, currentMaxLines = 4, otherMaxLines = 2),
    TIGHT(leastHeight = 28.dp, currentMaxLines = 2, otherMaxLines = 1),
}

@Composable
internal fun SubtitleLineList(lines: List<SubtitleLine>, current: Int, rows: LineRows, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var browsing by remember(lines) { mutableStateOf(false) }
    val seek by rememberUpdatedState<(SubtitleLine) -> Unit> {
        browsing = false
        onSeek(it.startMs)
    }
    LaunchedEffect(lines, dragged) {
        if (dragged) {
            browsing = true
        } else if (browsing) {
            snapshotFlow { list.isScrollInProgress }.first { !it }
            delay(RETURN_TO_CURRENT_MS)
            browsing = false
        }
    }
    LaunchedEffect(lines, current, browsing) { if (!browsing) list.center(current.coerceAtLeast(0)) }
    BoxWithConstraints(modifier) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(vertical = maxHeight / 2),
            modifier = Modifier.fillMaxSize().testTag(SUBTITLE_LINES_TAG),
        ) {
            itemsIndexed(lines) { index, line -> LineRow(line, index == current, rows) { seek(line) } }
        }
    }
}

@Composable
private fun LineRow(line: SubtitleLine, current: Boolean, rows: LineRows, onSeek: () -> Unit) {
    val seekLabel = stringResource(R.string.feature_audio_player_line_seek)
    val seek by rememberUpdatedState(onSeek)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = rows.leastHeight)
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { seek() }) }
            .semantics(mergeDescendants = true) {
                selected = current
                onClick(seekLabel) {
                    seek()
                    true
                }
            },
    ) {
        Text(
            line.text,
            style = if (current) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            fontWeight = if (current) FontWeight.Bold else null,
            color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = if (current) rows.currentMaxLines else rows.otherMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

private suspend fun LazyListState.center(index: Int) {
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    val row = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val middle = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    animateScrollBy(row.offset + row.size / 2f - middle)
}
