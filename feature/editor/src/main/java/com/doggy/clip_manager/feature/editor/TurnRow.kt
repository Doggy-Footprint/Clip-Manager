package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.doggy.clip_manager.feature.editor.engine.QuarterTurn

@Composable
internal fun TurnRow(turn: QuarterTurn, contentColor: Color, onTurnRight: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(turnLabel(turn)),
            color = contentColor,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        AssistChip(onClick = onTurnRight, label = { Text(stringResource(R.string.feature_editor_turn)) })
    }
}

private fun turnLabel(turn: QuarterTurn): Int = when (turn) {
    QuarterTurn.NONE -> R.string.feature_editor_turn_none
    QuarterTurn.RIGHT -> R.string.feature_editor_turn_right
    QuarterTurn.HALF -> R.string.feature_editor_turn_half
    QuarterTurn.LEFT -> R.string.feature_editor_turn_left
}
