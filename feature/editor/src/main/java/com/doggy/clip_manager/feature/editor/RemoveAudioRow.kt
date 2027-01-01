package com.doggy.clip_manager.feature.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.doggy.clip_manager.feature.editor.engine.ReadableSource
import com.doggy.clip_manager.feature.editor.engine.SourceVerdict

@Composable
internal fun RemoveAudioRow(source: SourceVerdict?, removeAudio: Boolean, contentColor: Color, onChange: (Boolean) -> Unit) {
    val silent = source is ReadableSource && source.audio.isEmpty()
    val enabled = source is ReadableSource && !silent
    val checked = removeAudio && !silent
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .minimumInteractiveComponentSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.feature_editor_remove_audio), color = contentColor, style = MaterialTheme.typography.bodySmall)
            if (silent) {
                Text(
                    stringResource(R.string.feature_editor_remove_audio_silent),
                    color = contentColor,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
