package com.doggy.clip_manager.feature.fileinfo

import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.VoteSide
import com.doggy.clip_manager.core.model.VoteStep
import com.doggy.clip_manager.core.model.Votes

@Composable
internal fun FileInfoSheet(viewModel: FileInfoViewModel, path: String, kind: MediaKind, onDismiss: () -> Unit) {
    val target = InfoTarget(path, kind)
    LaunchedEffect(viewModel, target) { viewModel.open(target) }
    val latest by viewModel.state.collectAsStateWithLifecycle()
    val alias = rememberSaveable(target) { mutableStateOf<String?>(null) }
    val tagInput = rememberLabelInput(target)
    val actorInput = rememberLabelInput(target)
    InfoSheetFrame(onDismiss) {
        val state = latest?.takeIf { it.target == target }
        val ready = state as? FileInfoState.Ready
        Header(
            fileName = path.substringAfterLast('/'),
            alias = ready?.info?.alias,
            favorite = ready?.info?.favorite,
            onFavorite = viewModel::toggleFavorite,
            onDismiss = onDismiss,
        )
        when (state) {
            null -> Note(R.string.feature_file_info_loading)
            is FileInfoState.Unreadable -> Note(R.string.feature_file_info_unreadable)
            is FileInfoState.Ready -> {
                LabelSection(R.string.feature_file_info_tags, target.tags, tagInput, state, state.knownTags, viewModel)
                LabelSection(R.string.feature_file_info_actors, LabelCategory.ACTORS, actorInput, state, state.knownActors, viewModel)
                if (kind == MediaKind.VIDEO) VoteSection(state.info.votes, viewModel::vote)
                AliasSection(state.info.alias.orEmpty(), alias, viewModel::setAlias)
            }
        }
    }
}

@Composable
private fun Header(fileName: String, alias: String?, favorite: Boolean?, onFavorite: () -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = dimensionResource(R.dimen.feature_file_info_padding)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(alias ?: fileName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (alias != null) {
                Text(
                    fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (favorite != null) {
            IconToggleButton(checked = favorite, onCheckedChange = { onFavorite() }) {
                Icon(if (favorite) ClipIcons.Favorite else ClipIcons.FavoriteBorder, stringResource(R.string.feature_file_info_favorite))
            }
        }
        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.feature_file_info_close)) }
    }
}

@Composable
private fun Note(@StringRes text: Int) {
    Text(stringResource(text), Modifier.padding(dimensionResource(R.dimen.feature_file_info_padding)))
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    val padding = dimensionResource(R.dimen.feature_file_info_padding)
    Column(Modifier.fillMaxWidth().padding(start = padding, end = padding, top = dimensionResource(R.dimen.feature_file_info_section_spacing))) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun LabelSection(
    @StringRes title: Int,
    category: LabelCategory,
    input: LabelInput,
    state: FileInfoState.Ready,
    known: List<StoredLabel>,
    viewModel: FileInfoViewModel,
) = Section(title) {
    LabelPicker(
        category = category,
        input = input,
        attached = state.info.attached(category).keys,
        known = known,
        onAdd = { viewModel.add(category, it) },
        onRemove = { viewModel.remove(category, it) },
    )
}

@Composable
private fun AliasSection(stored: String, typed: MutableState<String?>, onSave: (String) -> Unit) = Section(R.string.feature_file_info_alias) {
    val focus = LocalFocusManager.current
    var text by typed
    val shown = text ?: stored
    val changed = shown.trim() != stored
    val save = {
        if (changed) onSave(shown)
        focus.clearFocus()
    }
    OutlinedTextField(
        value = shown,
        onValueChange = { text = it },
        supportingText = { Text(stringResource(R.string.feature_file_info_alias_hint)) },
        trailingIcon = { TextButton(onClick = save, enabled = changed) { Text(stringResource(R.string.feature_file_info_save)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
        modifier = Modifier.fillMaxWidth().padding(top = dimensionResource(R.dimen.feature_file_info_item_spacing)),
    )
}

@Composable
private fun VoteSection(votes: Votes, onVote: (VoteSide, VoteStep) -> Unit) = Section(R.string.feature_file_info_votes) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing)),
        modifier = Modifier.padding(vertical = dimensionResource(R.dimen.feature_file_info_item_spacing)),
    ) {
        VoteButton(Icons.Rounded.ThumbUp, R.string.feature_file_info_like, votes.likes) { onVote(VoteSide.LIKE, it) }
        VoteButton(Icons.Rounded.ThumbDown, R.string.feature_file_info_dislike, votes.dislikes) { onVote(VoteSide.DISLIKE, it) }
        Text(stringResource(R.string.feature_file_info_score, votes.score))
    }
    Text(
        stringResource(R.string.feature_file_info_vote_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun VoteButton(icon: ImageVector, @StringRes label: Int, count: Int, onVote: (VoteStep) -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing)),
            modifier = Modifier
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.feature_file_info_vote_ten),
                    onLongClick = { onVote(VoteStep.PLUS_TEN) },
                    onClick = { onVote(VoteStep.PLUS_ONE) },
                )
                .heightIn(min = dimensionResource(R.dimen.feature_file_info_touch_target))
                .padding(horizontal = dimensionResource(R.dimen.feature_file_info_padding)),
        ) {
            Icon(icon, stringResource(label))
            Text("$count")
        }
    }
}
