package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.ui.formatTime
import kotlin.time.Duration

internal data class SleepTools(val sleep: Sleep?, val trackLeftMs: Long?) {
    val leftMs: Long? get() = when (sleep) {
        is Sleep.In -> sleep.remainingMs
        Sleep.AtTheEndOfTheTrack -> trackLeftMs
        null -> null
    }
}

internal data class SleepActions(
    val onStartIn: (Duration) -> Unit = {},
    val onStartAtTheEndOfTheTrack: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

internal fun trackLeftMs(playback: PlaybackState, positionMs: Long, speed: Float): Long? =
    (playback as? PlaybackState.Loaded)?.let { ((it.durationMs - positionMs).coerceAtLeast(0) / speed).toLong() }

@Composable
internal fun SleepButton(tools: SleepTools, actions: SleepActions) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        SleepStatus(tools) { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SLEEP_LENGTHS.forEach { length ->
                Choice(stringResource(R.string.feature_audio_player_sleep_minutes, length.inWholeMinutes)) {
                    expanded = false
                    actions.onStartIn(length)
                }
            }
            Choice(stringResource(R.string.feature_audio_player_sleep_end_of_track), chosen = tools.sleep == Sleep.AtTheEndOfTheTrack) {
                expanded = false
                actions.onStartAtTheEndOfTheTrack()
            }
            if (tools.sleep != null) {
                Choice(stringResource(R.string.feature_audio_player_sleep_off)) {
                    expanded = false
                    actions.onCancel()
                }
            }
        }
    }
}

@Composable
private fun SleepStatus(tools: SleepTools, onClick: () -> Unit) {
    val left = tools.leftMs?.let { formatTime(it) }
    if (left != null) {
        val description = stringResource(R.string.feature_audio_player_sleep_left, left)
        TextButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
            Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(left, modifier = Modifier.padding(start = 4.dp))
        }
    } else {
        IconButton(onClick = onClick) {
            Icon(
                Icons.Rounded.Bedtime,
                contentDescription = stringResource(R.string.feature_audio_player_sleep),
                tint = if (tools.sleep == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Choice(label: String, chosen: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { if (chosen) Icon(Icons.Rounded.Check, contentDescription = null) },
        onClick = onClick,
    )
}
