package com.doggy.clip_manager.feature.fileinfo

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.Male
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.model.TagGender

@Stable
internal class LabelInput(text: String = "", gender: TagGender = TagGender.NONE) {
    var text by mutableStateOf(text)
    var gender by mutableStateOf(gender)

    val label: Label? get() = Label.parse(text, gender)

    fun take(): Label? = label?.also { text = "" }

    companion object {
        val Saver: Saver<LabelInput, Any> = listSaver(
            save = { listOf(it.text, it.gender.name) },
            restore = { (text, gender) -> LabelInput(text, TagGender.valueOf(gender)) },
        )
    }
}

@Composable
internal fun rememberLabelInput(vararg owner: Any?): LabelInput = rememberSaveable(*owner, saver = LabelInput.Saver) { LabelInput() }

@Composable
internal fun LabelPicker(
    category: LabelCategory,
    input: LabelInput,
    attached: Collection<Label>,
    known: List<StoredLabel>,
    onAdd: (Label) -> Unit,
    onRemove: (Label) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing))
    val addTyped: () -> Unit = { input.take()?.let(onAdd) }
    val gapUnderTitle = if (attached.isEmpty() && !category.hasGender) dimensionResource(R.dimen.feature_file_info_item_spacing) else 0.dp
    Column(modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = spacing) {
            attached.forEach { label -> key(label.key) { AttachedChip(label) { onRemove(label) } } }
        }
        if (category.hasGender) GenderChoice(input.gender) { input.gender = it }
        OutlinedTextField(
            value = input.text,
            onValueChange = { input.text = it },
            placeholder = { Text(stringResource(category.inputHint())) },
            trailingIcon = {
                IconButton(onClick = addTyped, enabled = input.label != null) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.feature_file_info_add))
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addTyped() }),
            modifier = Modifier.fillMaxWidth().padding(top = gapUnderTitle),
        )
        val suggestions = remember(known, attached, input.text) {
            val taken = attached.mapTo(HashSet()) { it.key }
            known.matching(input.text).filterNot { it.label.key in taken }
        }
        val scroll = rememberLazyListState()
        LaunchedEffect(input.text, suggestions.firstOrNull()?.id) { scroll.scrollToItem(0) }
        LazyRow(state = scroll, horizontalArrangement = spacing) {
            items(suggestions, key = { it.id }) { suggestion ->
                SuggestedChip(suggestion) {
                    input.text = ""
                    onAdd(suggestion.label)
                }
            }
        }
    }
}

@StringRes
private fun LabelCategory.inputHint(): Int =
    if (this == LabelCategory.ACTORS) R.string.feature_file_info_actor_input else R.string.feature_file_info_tag_input

@Composable
private fun AttachedChip(label: Label, onRemove: () -> Unit) {
    InputChip(
        selected = false,
        onClick = onRemove,
        label = { LabelText(label) },
        trailingIcon = { LabelIcon(Icons.Rounded.Close, R.string.feature_file_info_detach) },
    )
}

@Composable
private fun SuggestedChip(suggestion: StoredLabel, onAdd: () -> Unit) {
    SuggestionChip(
        onClick = onAdd,
        label = { LabelText(suggestion.label) },
        icon = if (suggestion.starred) ({ LabelIcon(Icons.Rounded.Star, R.string.feature_file_info_starred) }) else null,
    )
}

@Composable
internal fun LabelText(label: Label, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_label_icon_gap)),
    ) {
        when (label.gender) {
            TagGender.FEMALE -> LabelIcon(Icons.Rounded.Female, label.gender.title())
            TagGender.MALE -> LabelIcon(Icons.Rounded.Male, label.gender.title())
            TagGender.NONE -> Unit
        }
        Text(label.name.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LabelIcon(icon: ImageVector, @StringRes description: Int) {
    Icon(icon, stringResource(description), Modifier.size(dimensionResource(R.dimen.feature_file_info_label_icon_size)))
}

@StringRes
private fun TagGender.title(): Int = when (this) {
    TagGender.NONE -> R.string.feature_file_info_gender_none
    TagGender.FEMALE -> R.string.feature_file_info_gender_female
    TagGender.MALE -> R.string.feature_file_info_gender_male
}

@Composable
private fun GenderChoice(selected: TagGender, onSelect: (TagGender) -> Unit) = ChoiceChips(TagGender.entries, selected, onSelect) { stringResource(it.title()) }

@Composable
internal fun <T> ChoiceChips(choices: List<T>, selected: T?, onSelect: (T) -> Unit, title: @Composable (T) -> String) {
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing)),
    ) {
        choices.forEach { choice ->
            FilterChip(
                selected = choice == selected,
                onClick = { onSelect(choice) },
                label = { Text(title(choice)) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}
