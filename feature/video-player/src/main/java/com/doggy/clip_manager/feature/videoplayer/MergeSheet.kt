package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MergeSheet(viewModel: MergeViewModel, onResult: (MergeResult) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        MergeContent(viewModel, onResult)
    }
}

@Composable
internal fun MergeContent(viewModel: MergeViewModel, onResult: (MergeResult) -> Unit) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Column {
        SectionTitle(R.string.feature_video_player_merge_title)
        Text(
            text = stringResource(R.string.feature_video_player_merge_head, viewModel.head.name),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = padding),
        )
        OutlinedTextField(
            value = viewModel.query,
            onValueChange = { viewModel.query = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.feature_video_player_merge_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = padding, vertical = padding / 2).testTag("mergeSearch"),
        )
        LazyColumn(Modifier.weight(1f, fill = false)) {
            itemsIndexed(viewModel.picks, key = { _, video -> video.path }) { index, video -> PickedRow(index + 1, video, viewModel::remove) }
            val found = viewModel.found
            if (found.isEmpty()) item { NothingFound() }
            items(found, key = { it.path }) { video -> FoundRow(video, viewModel::pick) }
        }
        Button(
            onClick = {
                busy = true
                scope.launch { onResult(viewModel.confirm()) }
            },
            enabled = !busy && (viewModel.picks.isNotEmpty() || viewModel.dissolves),
            modifier = Modifier.fillMaxWidth().padding(padding),
        ) {
            Text(
                when {
                    viewModel.dissolves -> stringResource(R.string.feature_video_player_merge_dissolve)
                    viewModel.picks.isEmpty() -> stringResource(R.string.feature_video_player_merge_confirm_none)
                    else -> stringResource(R.string.feature_video_player_merge_confirm, viewModel.picks.size + 1)
                },
            )
        }
    }
}

@Composable
private fun NothingFound() {
    Text(
        text = stringResource(R.string.feature_video_player_merge_none),
        modifier = Modifier.padding(dimensionResource(R.dimen.feature_video_player_quick_menu_padding)),
    )
}

@Composable
private fun PickedRow(number: Int, video: File, onRemove: (File) -> Unit) = VideoRow(video, Modifier, leading = {
    Text(
        text = "$number",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(dimensionResource(R.dimen.feature_video_player_merge_leading_width)),
    )
}) {
    IconButton(onClick = { onRemove(video) }) {
        Icon(Icons.Rounded.Close, stringResource(R.string.feature_video_player_merge_remove, video.name))
    }
}

@Composable
private fun FoundRow(video: File, onPick: (File) -> Unit) = VideoRow(
    video,
    Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.feature_video_player_merge_pick)) { onPick(video) },
    leading = {
        Icon(
            Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.width(dimensionResource(R.dimen.feature_video_player_merge_leading_width)),
        )
    },
)

@Composable
private fun VideoRow(video: File, behavior: Modifier, leading: @Composable () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    val padding = dimensionResource(R.dimen.feature_video_player_quick_menu_padding)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(behavior)
            .heightIn(min = dimensionResource(R.dimen.feature_video_player_action_button_size))
            .padding(start = padding, end = padding / 2),
    ) {
        leading()
        Column(Modifier.weight(1f).padding(horizontal = padding / 2, vertical = padding / 4)) {
            Text(video.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = video.parentFile?.name.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}
