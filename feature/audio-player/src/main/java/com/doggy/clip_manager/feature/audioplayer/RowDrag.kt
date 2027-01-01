package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.doggy.clip_manager.core.extension.OpenRequest
import kotlinx.coroutines.flow.collectLatest

private const val SCROLL_PER_OVERSHOOT = 0.2f
private const val MAX_ROWS_PER_FRAME = 0.4f

@Stable
internal class RowDrag(tracks: List<OpenRequest.File>, private val list: LazyListState, private val onDrop: (OpenRequest.File, Int) -> Unit) {
    var tracks by mutableStateOf(tracks)
        private set
    private var held by mutableStateOf<OpenRequest.File?>(null)
    private var wantedTop by mutableFloatStateOf(0f)

    fun holds(track: OpenRequest.File): Boolean = held == track

    fun shift(): Float = heldRow()?.let { topInside(it) - it.offset } ?: 0f

    fun start(track: OpenRequest.File) {
        held = track
        wantedTop = heldRow()?.offset?.toFloat() ?: 0f
    }

    fun by(amount: Float) {
        wantedTop += amount
        settle()
    }

    fun drop() {
        held?.let { onDrop(it, tracks.indexOf(it)) }
        held = null
    }

    suspend fun scrollAtTheEdges() = snapshotFlow { overshoot() != 0f }.collectLatest { outside ->
        while (outside) {
            withFrameNanos {}
            val most = (heldRow()?.size ?: 0) * MAX_ROWS_PER_FRAME
            if (list.scrollBy((overshoot() * SCROLL_PER_OVERSHOOT).coerceIn(-most, most)) == 0f) break
            settle()
        }
    }

    private fun settle() {
        val track = held ?: return
        val row = heldRow() ?: return
        val top = topInside(row)
        val rows = list.layoutInfo.visibleItemsInfo
        val others = tracks - track
        val passedBelow = rows.lastOrNull { it.index > row.index && top + row.size > it.middle }
        val passedAbove = rows.firstOrNull { it.index < row.index && top < it.middle }
        val to = when {
            passedBelow != null -> others.indexOfFirst { it.mediaId == passedBelow.key } + 1
            passedAbove != null -> others.indexOfFirst { it.mediaId == passedAbove.key }
            else -> return
        }
        if (tracks.getOrNull(to) == track) return
        tracks = tracks.moved(track, to)
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
    }

    private fun heldRow(): LazyListItemInfo? = held?.mediaId?.let { id -> list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } }

    private fun topInside(row: LazyListItemInfo): Float = with(list.layoutInfo) {
        wantedTop.coerceIn(viewportStartOffset.toFloat(), (viewportEndOffset - row.size).coerceAtLeast(viewportStartOffset).toFloat())
    }

    private fun overshoot(): Float = heldRow()?.let { wantedTop - topInside(it) } ?: 0f
}

private val LazyListItemInfo.middle: Float get() = offset + size / 2f
