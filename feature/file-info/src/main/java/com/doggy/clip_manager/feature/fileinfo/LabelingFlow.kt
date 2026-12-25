package com.doggy.clip_manager.feature.fileinfo

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.component.KeyboardSafeDialog
import com.doggy.clip_manager.core.model.MediaKind

@Composable
internal fun LabelingFlow(viewModel: LabelingViewModel, onMessage: (String) -> Unit) {
    val labeling by viewModel.state.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    when (val current = labeling) {
        is Labeling.Choosing -> LabelingDialog(current, viewModel)
        is Labeling.Reading -> ReadingDialog(current.progress, viewModel::cancel)
        null -> Unit
    }
    result?.let { done ->
        val message = done.message()
        LaunchedEffect(done) {
            onMessage(message)
            viewModel.consumeResult()
        }
    }
}

@Composable
private fun LabelingResult.message(): String {
    val done = when (purpose) {
        LabelingPurpose.TAGS -> R.string.feature_file_info_result_tags
        LabelingPurpose.ACTORS -> R.string.feature_file_info_result_actors
    }
    return listOfNotNull(
        stringResource(done, stringResource(kind.title()), labeled),
        if (unreadable > 0) stringResource(R.string.feature_file_info_result_unreadable, unreadable) else null,
        if (withoutPath > 0) stringResource(R.string.feature_file_info_result_without_path, withoutPath) else null,
    ).joinToString(". ")
}

@StringRes
internal fun MediaKind.title(): Int = when (this) {
    MediaKind.VIDEO -> R.string.feature_file_info_kind_video
    MediaKind.AUDIO -> R.string.feature_file_info_kind_audio
    MediaKind.IMAGE -> R.string.feature_file_info_kind_image
}

@Composable
private fun LabelingDialog(choice: Labeling.Choosing, viewModel: LabelingViewModel) {
    val known by viewModel.known.collectAsStateWithLifecycle()
    val input = rememberLabelInput(choice.category)
    val title = when (choice.purpose) {
        LabelingPurpose.TAGS -> R.string.feature_file_info_label_tags_title
        LabelingPurpose.ACTORS -> R.string.feature_file_info_label_actors_title
    }
    KeyboardSafeDialog(
        onDismissRequest = viewModel::cancel,
        title = { Text(stringResource(title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_file_info_item_spacing)),
            ) {
                if (choice.asksKind) {
                    Text(stringResource(R.string.feature_file_info_label_kind_question))
                    ChoiceChips(MediaKind.entries, choice.kind, viewModel::chooseKind) {
                        stringResource(R.string.feature_file_info_kind_count, stringResource(it.title()), choice.counts[it] ?: 0)
                    }
                }
                Targets(choice)
                choice.category?.let { LabelPicker(it, input, choice.chosen, known, viewModel::add, viewModel::remove) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    input.take()?.let(viewModel::add)
                    viewModel.apply()
                },
                enabled = !choice.counting && choice.count > 0 && (choice.chosen.isNotEmpty() || input.label != null),
            ) { Text(stringResource(R.string.feature_file_info_label_apply)) }
        },
        dismissButton = { TextButton(onClick = viewModel::cancel) { Text(stringResource(R.string.feature_file_info_cancel)) } },
    )
}

@Composable
private fun Targets(choice: Labeling.Choosing) {
    if (choice.counting) {
        Text(stringResource(R.string.feature_file_info_label_counting))
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    val kind = choice.kind
    if (kind != null && choice.count > 0) {
        Text(stringResource(R.string.feature_file_info_label_target, stringResource(kind.title()), choice.count))
    } else if (kind != null && !choice.counting) {
        Text(stringResource(R.string.feature_file_info_label_no_target))
    }
    if (choice.withoutPath > 0) {
        Text(
            stringResource(R.string.feature_file_info_label_without_path, choice.withoutPath),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
