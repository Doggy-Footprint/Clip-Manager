package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.feature.editor.engine.FlipRange
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.core.ui.formatTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FlipSection(
    viewModel: EditorViewModel,
    contentColor: androidx.compose.ui.graphics.Color,
    padding: androidx.compose.ui.unit.Dp,
) {
    Column(verticalArrangement = Arrangement.spacedBy(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.feature_editor_flip_section),
                color = contentColor,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            AssistChip(
                onClick = { viewModel.addFlip(horizontal = true, vertical = false) },
                label = { Text(stringResource(R.string.feature_editor_flip_add)) },
            )
        }
        viewModel.flips.forEachIndexed { index, flipRange ->
            FlipRow(
                flipRange = flipRange,
                durationUs = viewModel.durationUs,
                contentColor = contentColor,
                onRangeChange = { start, end -> viewModel.updateFlip(index, flipRange.copy(range = TimeRange(start, end))) },
                onHorizontalChange = { value -> viewModel.updateFlip(index, flipRange.copy(horizontal = value)) },
                onVerticalChange = { value -> viewModel.updateFlip(index, flipRange.copy(vertical = value)) },
                onRemove = { viewModel.removeFlip(index) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlipRow(
    flipRange: FlipRange,
    durationUs: Long,
    contentColor: androidx.compose.ui.graphics.Color,
    onRangeChange: (startUs: Long, endUs: Long) -> Unit,
    onHorizontalChange: (Boolean) -> Unit,
    onVerticalChange: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    R.string.feature_editor_flip_item,
                    formatTime(flipRange.range.startUs / US_PER_MS),
                    formatTime(flipRange.range.endUs / US_PER_MS),
                ),
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = flipRange.horizontal,
                onClick = { onHorizontalChange(!flipRange.horizontal) },
                label = { Text(stringResource(R.string.feature_editor_flip_horizontal)) },
            )
            FilterChip(
                selected = flipRange.vertical,
                onClick = { onVerticalChange(!flipRange.vertical) },
                label = { Text(stringResource(R.string.feature_editor_flip_vertical)) },
            )
            TextButton(onClick = onRemove) { Text(stringResource(R.string.feature_editor_remove)) }
        }
        EditorRangeSlider(range = flipRange.range, durationUs = durationUs, enabled = true, onRangeChange = onRangeChange)
    }
}
