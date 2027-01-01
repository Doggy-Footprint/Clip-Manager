package com.doggy.clip_manager.feature.media_grid

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.IndeterminateCheckBox
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.component.KeyboardSafeDialog
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.matchKeyOf

internal const val LABEL_FIND_FIELD_TAG = "labelFindField"

@Composable
internal fun LabelFilterDialog(
    kind: MediaKind,
    filter: GridFilter,
    choices: LabelChoices,
    onFilter: ((GridFilter) -> GridFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var find by rememberSaveable { mutableStateOf("") }
    var ruleOnTap by rememberSaveable { mutableStateOf(LabelRule.INCLUDE) }
    val tags = choices.tags.offered(filter.tagRules.keys, find)
    val actors = choices.actors.offered(filter.actorRules.keys, find)
    val spacing = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_dialog_spacing))
    KeyboardSafeDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_media_grid_filter)) },
        text = {
            Column(verticalArrangement = spacing) {
                OutlinedTextField(
                    value = find,
                    onValueChange = { find = it },
                    placeholder = { Text(stringResource(R.string.feature_media_grid_filter_find), maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().testTag(LABEL_FIND_FIELD_TAG),
                )
                LazyColumn {
                    if (kind == MediaKind.VIDEO) item { WatchStates(filter.watchStates, onToggle = { state -> onFilter { it.togglingWatchState(state) } }) }
                    item {
                        FilterChip(
                            selected = filter.untaggedOnly,
                            onClick = { onFilter { it.togglingUntagged() } },
                            label = { Text(stringResource(R.string.feature_media_grid_filter_untagged)) },
                        )
                    }
                    if (kind == MediaKind.IMAGE) item { RuleOnTap(ruleOnTap, onChoose = { ruleOnTap = it }) }
                    item {
                        Text(
                            stringResource(
                                if (kind == MediaKind.IMAGE) R.string.feature_media_grid_filter_hint_images else R.string.feature_media_grid_filter_hint,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (tags.isEmpty() && actors.isEmpty()) {
                        item { Text(stringResource(R.string.feature_media_grid_filter_none), Modifier.padding(vertical = dimensionResource(R.dimen.feature_media_grid_dialog_spacing))) }
                    }
                    labels(R.string.feature_media_grid_filter_tags, "tag", tags, filter.tagRules) { id, exclude ->
                        onFilter { it.togglingTag(id, if (exclude) LabelRule.EXCLUDE else ruleOnTap) }
                    }
                    labels(R.string.feature_media_grid_filter_actors, "actor", actors, filter.actorRules) { id, exclude ->
                        onFilter { it.togglingActor(id, if (exclude) LabelRule.EXCLUDE else LabelRule.INCLUDE) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_media_grid_filter_done)) } },
        dismissButton = {
            TextButton(onClick = { onFilter { it.withoutRules() } }, enabled = filter.ruleCount > 0) {
                Text(stringResource(R.string.feature_media_grid_filter_clear))
            }
        },
    )
}

@Composable
private fun WatchStates(chosen: Set<WatchState>, onToggle: (WatchState) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_dialog_spacing))) {
        WatchState.entries.forEach { state ->
            FilterChip(selected = state in chosen, onClick = { onToggle(state) }, label = { Text(stringResource(state.label())) })
        }
    }
}

@StringRes
internal fun WatchState.label(): Int = when (this) {
    WatchState.UNWATCHED -> R.string.feature_media_grid_unwatched
    WatchState.STARTED -> R.string.feature_media_grid_started
    WatchState.FINISHED -> R.string.feature_media_grid_finished
}

private fun List<LabelChoice>.offered(chosen: Set<Long>, find: String): List<LabelChoice> {
    val wanted = matchKeyOf(find)
    return filter { (it.cards > 0 || it.id in chosen) && wanted in matchKeyOf(it.name) }
}

@Composable
private fun RuleOnTap(chosen: LabelRule, onChoose: (LabelRule) -> Unit) {
    FlowRow(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_dialog_spacing)),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.feature_media_grid_filter_rule_on_tap))
        LabelRule.entries.forEach { rule ->
            FilterChip(
                selected = rule == chosen,
                onClick = { onChoose(rule) },
                label = { Text(stringResource(rule.label())) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

private fun LazyListScope.labels(
    title: Int,
    keyPrefix: String,
    labels: List<LabelChoice>,
    rules: Map<Long, LabelRule>,
    onToggle: (id: Long, exclude: Boolean) -> Unit,
) {
    if (labels.isEmpty()) return
    item(key = keyPrefix) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = dimensionResource(R.dimen.feature_media_grid_dialog_spacing)),
        )
    }
    items(labels, key = { "$keyPrefix-${it.id}" }) { label ->
        LabelRow(label, rules[label.id], onTap = { onToggle(label.id, false) }, onLongPress = { onToggle(label.id, true) })
    }
}

@Composable
private fun LabelRow(label: LabelChoice, rule: LabelRule?, onTap: () -> Unit, onLongPress: () -> Unit) {
    val ruleName = rule?.let { stringResource(it.label()) }.orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.feature_media_grid_touch_target))
            .background(rule.color(), MaterialTheme.shapes.small)
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress,
                onLongClickLabel = stringResource(R.string.feature_media_grid_rule_exclude),
            )
            .semantics {
                selected = rule != null
                stateDescription = ruleName
            }
            .padding(horizontal = dimensionResource(R.dimen.feature_media_grid_dialog_spacing)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_dialog_spacing)),
    ) {
        Icon(rule.mark(), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (rule != null) {
            Text(
                ruleName,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.widthIn(min = dimensionResource(R.dimen.feature_media_grid_rule_width)),
            )
        }
        Text(labelText(label.name, label.gender), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (label.starred) {
            Icon(Icons.Rounded.Star, contentDescription = stringResource(R.string.feature_media_grid_starred), tint = MaterialTheme.colorScheme.secondary)
        }
        Text("${label.cards}", style = MaterialTheme.typography.labelMedium)
    }
}

private fun LabelRule?.mark(): ImageVector = when (this) {
    null -> Icons.Rounded.CheckBoxOutlineBlank
    LabelRule.INCLUDE, LabelRule.ANY_OF -> Icons.Rounded.CheckBox
    LabelRule.EXCLUDE -> Icons.Rounded.IndeterminateCheckBox
}

@Composable
private fun LabelRule?.color(): Color = when (this) {
    null -> Color.Transparent
    LabelRule.INCLUDE -> MaterialTheme.colorScheme.primaryContainer
    LabelRule.ANY_OF -> MaterialTheme.colorScheme.secondaryContainer
    LabelRule.EXCLUDE -> MaterialTheme.colorScheme.errorContainer
}
