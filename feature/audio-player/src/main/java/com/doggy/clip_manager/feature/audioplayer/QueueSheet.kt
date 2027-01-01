package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource

internal const val QUEUE_TAG = "queue"

internal data class QueueActions(
    val onPlay: (OpenRequest.File) -> Unit,
    val onMove: (track: OpenRequest.File, to: Int) -> Unit,
    val onRemove: (OpenRequest.File) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueSheet(tracks: QueueTracks, currentId: String, shuffled: Boolean, actions: QueueActions, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        QueueList(tracks, currentId, shuffled, actions)
    }
}

@Composable
internal fun QueueList(tracks: QueueTracks, currentId: String, shuffled: Boolean, actions: QueueActions, modifier: Modifier = Modifier) {
    val list = rememberLazyListState(tracks.inPlayOrder.indexOfFirst { it.mediaId == currentId }.minus(1).coerceAtLeast(0))
    val onMove by rememberUpdatedState(actions.onMove)
    val drag = remember(tracks.inPlayOrder) { RowDrag(tracks.inPlayOrder, list) { track, to -> onMove(track, to) } }
    val movable = !shuffled && drag.tracks.size > 1
    LaunchedEffect(drag) { drag.scrollAtTheEdges() }
    Column(modifier) {
        QueueHeader(drag.tracks.size, shuffled)
        LazyColumn(state = list, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp), modifier = Modifier.testTag(QUEUE_TAG)) {
            itemsIndexed(drag.tracks, key = { _, track -> track.mediaId }) { index, track ->
                QueueRow(
                    number = index + 1,
                    track = track,
                    current = track.mediaId == currentId,
                    unreadable = track.mediaId in tracks.unreadable,
                    drag = drag.takeIf { movable },
                    moves = if (movable) listOf(index - 1, index + 1).filter { it in drag.tracks.indices } else emptyList(),
                    actions = actions,
                    modifier = if (drag.holds(track)) Modifier.zIndex(1f).graphicsLayer { translationY = drag.shift() } else Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun QueueHeader(count: Int, shuffled: Boolean) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.feature_audio_player_queue), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.feature_audio_player_work_tracks, count),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (shuffled) {
            Text(
                stringResource(R.string.feature_audio_player_queue_shuffled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QueueRow(
    number: Int,
    track: OpenRequest.File,
    current: Boolean,
    unreadable: Boolean,
    drag: RowDrag?,
    moves: List<Int>,
    actions: QueueActions,
    modifier: Modifier,
) {
    val name = track.source.name
    val up = stringResource(R.string.feature_audio_player_queue_move_up)
    val down = stringResource(R.string.feature_audio_player_queue_move_down)
    val accessibleMoves = moves.map { to ->
        CustomAccessibilityAction(if (to < number) up else down) {
            actions.onMove(track, to)
            true
        }
    }
    ListItem(
        headlineContent = { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = supportingLine(track, unreadable),
        leadingContent = { Place(number, current) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (drag != null) DragHandle(track, drag)
                IconButton(onClick = { actions.onRemove(track) }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_audio_player_queue_remove, name))
                }
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = when {
                current -> MaterialTheme.colorScheme.secondaryContainer
                drag?.holds(track) == true -> MaterialTheme.colorScheme.surfaceContainerHighest
                else -> Color.Transparent
            },
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button) { actions.onPlay(track) }
            .semantics {
                selected = current
                customActions = accessibleMoves
            },
    )
}

@Composable
private fun Place(number: Int, current: Boolean) {
    Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.Center) {
        if (current) {
            Icon(ClipIcons.Audio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        } else {
            Text("$number", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

private fun supportingLine(track: OpenRequest.File, unreadable: Boolean): (@Composable () -> Unit)? {
    val folder = (track.source as? FileOperationSource.Archived)?.path?.folder.orEmpty()
    return when {
        unreadable -> {
            { Text(stringResource(R.string.feature_audio_player_open_failed), color = MaterialTheme.colorScheme.error) }
        }
        folder.isNotEmpty() -> {
            { Text(folder, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
        }
        else -> null
    }
}

@Composable
private fun DragHandle(track: OpenRequest.File, drag: RowDrag) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(48.dp).pointerInput(drag, track) {
            detectVerticalDragGestures(
                onDragStart = { drag.start(track) },
                onDragEnd = drag::drop,
                onDragCancel = drag::drop,
            ) { change, amount ->
                change.consume()
                drag.by(amount)
            }
        },
    ) {
        Icon(Icons.Rounded.DragHandle, contentDescription = stringResource(R.string.feature_audio_player_queue_reorder, track.source.name))
    }
}
