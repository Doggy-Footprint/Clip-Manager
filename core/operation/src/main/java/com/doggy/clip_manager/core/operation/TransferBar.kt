package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private val BarPadding = 4.dp
private val BarSpacing = 8.dp

@Composable
fun TransferBar(count: Int, move: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val staged = stringResource(if (move) R.string.core_operation_staged_move else R.string.core_operation_staged_copy, count)
    val confirm = stringResource(if (move) R.string.core_operation_move_here else R.string.core_operation_copy_here)
    val cancel = stringResource(R.string.core_operation_cancel)
    val buttons = @Composable { padding: PaddingValues ->
        TextButton(onClick = onCancel) { Text(cancel) }
        Button(onClick = onConfirm, contentPadding = padding) { Text(confirm) }
    }
    FirstFitting(
        listOf(
            @Composable {
                BarRow {
                    Text(staged, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    buttons(ButtonDefaults.ContentPadding)
                }
            },
            @Composable { BarRow { buttons(ButtonDefaults.TextButtonContentPadding) } },
            @Composable {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, contentDescription = cancel) }
                    FilledIconButton(onClick = onConfirm) { Icon(Icons.Rounded.ContentPaste, contentDescription = confirm) }
                }
            },
        ),
        modifier.fillMaxWidth(),
    )
}

@Composable
private fun BarRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(BarPadding),
        horizontalArrangement = Arrangement.spacedBy(BarSpacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
