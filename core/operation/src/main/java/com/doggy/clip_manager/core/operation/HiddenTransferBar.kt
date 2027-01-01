package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.data.operation.TransferProgress

private val MaxWidth = 420.dp
private val MinHeight = 48.dp
private val SideGap = 16.dp
private val ItemGap = 12.dp
private val Elevation = 6.dp

@Composable
internal fun HiddenTransferBar(
    progress: TransferProgress,
    kind: TransferKind,
    onShow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onShow,
        modifier = modifier.widthIn(max = MaxWidth),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = Elevation,
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = MinHeight).padding(start = SideGap, end = if (kind.cancellable) 0.dp else SideGap),
                horizontalArrangement = Arrangement.spacedBy(ItemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(kind.title, style = MaterialTheme.typography.labelLarge)
                Text(
                    progress.currentName ?: stringResource(R.string.core_operation_preparing),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                progress.percent()?.let { Text(stringResource(R.string.core_operation_percent, it), style = MaterialTheme.typography.labelLarge) }
                if (kind.cancellable) {
                    IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.core_operation_cancel)) }
                }
            }
            TransferProgressLine(progress, Modifier.fillMaxWidth())
        }
    }
}
