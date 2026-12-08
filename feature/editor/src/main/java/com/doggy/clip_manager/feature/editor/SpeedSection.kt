package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.feature.editor.engine.SpeedRange
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.core.ui.formatTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedSection(
    viewModel: EditorViewModel,
    contentColor: androidx.compose.ui.graphics.Color,
    padding: androidx.compose.ui.unit.Dp,
) {
    Column(verticalArrangement = Arrangement.spacedBy(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.feature_editor_speed_section),
                color = contentColor,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            AssistChip(
                onClick = { viewModel.addSpeed(1f) },
                label = { Text(stringResource(R.string.feature_editor_speed_add)) },
            )
        }
        viewModel.speeds.forEachIndexed { index, speedRange ->
            SpeedRow(
                speedRange = speedRange,
                durationUs = viewModel.durationUs,
                contentColor = contentColor,
                onRangeChange = { start, end -> viewModel.updateSpeed(index, speedRange.copy(range = TimeRange(start, end))) },
                onSpeedChange = { speed -> viewModel.updateSpeed(index, speedRange.copy(speed = speed)) },
                onRemove = { viewModel.removeSpeed(index) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedRow(
    speedRange: SpeedRange,
    durationUs: Long,
    contentColor: androidx.compose.ui.graphics.Color,
    onRangeChange: (startUs: Long, endUs: Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            var expanded by remember { mutableStateOf(false) }
            Box(modifier = Modifier.weight(1f)) {
                TextButton(onClick = { expanded = true }) {
                    Text(
                        stringResource(
                            R.string.feature_editor_speed_item,
                            speedRange.speed,
                            formatTime(speedRange.range.startUs / US_PER_MS),
                            formatTime(speedRange.range.endUs / US_PER_MS),
                        ),
                        color = contentColor,
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    SPEED_STEPS.forEach { step ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_editor_speed_step, step)) },
                            onClick = {
                                onSpeedChange(step)
                                expanded = false
                            },
                        )
                    }
                }
            }
            TextButton(onClick = onRemove) { Text(stringResource(R.string.feature_editor_remove)) }
        }
        EditorRangeSlider(range = speedRange.range, durationUs = durationUs, enabled = true, onRangeChange = onRangeChange)
    }
}
