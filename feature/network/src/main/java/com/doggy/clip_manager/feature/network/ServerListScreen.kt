package com.doggy.clip_manager.feature.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.doggy.clip_manager.core.designsystem.component.EmptyState
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

@Composable
internal fun ServerListScreen(
    saved: SavedServers,
    compact: Boolean,
    onConnect: (RemoteServer) -> Unit,
    onAdd: () -> Unit,
    onEdit: (RemoteServer) -> Unit,
    onRemove: (RemoteServer) -> Unit,
    onStartOver: () -> Unit,
) {
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var startingOver by rememberSaveable { mutableStateOf(false) }
    when (saved) {
        SavedServers.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        SavedServers.Unreadable -> Notice(
            compact = compact,
            icon = ClipIcons.Lock,
            title = stringResource(R.string.feature_network_unreadable_title),
            body = stringResource(R.string.feature_network_unreadable_body),
            actionLabel = stringResource(R.string.feature_network_start_over),
            onAction = { startingOver = true },
        )
        is SavedServers.Readable -> if (saved.servers.isEmpty()) {
            Notice(
                compact = compact,
                icon = Icons.Rounded.Lan,
                title = stringResource(R.string.feature_network_empty_title),
                body = stringResource(R.string.feature_network_empty_body),
                actionLabel = stringResource(R.string.feature_network_add),
                onAction = onAdd,
            )
        } else {
            Servers(saved.servers, compact, onConnect, onAdd, onEdit) { removing = it.id }
        }
    }
    (saved as? SavedServers.Readable)?.servers?.firstOrNull { it.id == removing }?.let { server ->
        Confirm(
            title = stringResource(R.string.feature_network_remove_title, server.name),
            text = stringResource(R.string.feature_network_remove_body),
            confirmLabel = stringResource(R.string.feature_network_remove),
            onConfirm = { onRemove(server) },
            onDismiss = { removing = null },
        )
    }
    if (startingOver) {
        Confirm(
            title = stringResource(R.string.feature_network_start_over_title),
            text = stringResource(R.string.feature_network_start_over_body),
            confirmLabel = stringResource(R.string.feature_network_start_over),
            onConfirm = onStartOver,
            onDismiss = { startingOver = false },
        )
    }
}

@Composable
private fun Servers(
    servers: List<RemoteServer>,
    compact: Boolean,
    onConnect: (RemoteServer) -> Unit,
    onAdd: () -> Unit,
    onEdit: (RemoteServer) -> Unit,
    onRemove: (RemoteServer) -> Unit,
) {
    LazyVerticalGrid(
        columns = if (compact) GridCells.Fixed(1) else GridCells.Adaptive(dimensionResource(R.dimen.feature_network_row_min_width)),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(dimensionResource(R.dimen.feature_network_list_padding)),
    ) {
        items(servers, key = { it.id }) { server ->
            val modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { onConnect(server) }
            if (compact) return@items CompactCell(Icons.Rounded.Lan, server.name, modifier)
            ListItem(
                headlineContent = { Text(server.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(stringResource(R.string.feature_network_server_place, server.host, server.share), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Icon(Icons.Rounded.Lan, contentDescription = null) },
                trailingContent = { ServerMenu(server, onEdit, onRemove) },
                modifier = modifier,
            )
        }
        item {
            val modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onAdd)
            val label = stringResource(R.string.feature_network_add)
            if (compact) return@item CompactCell(Icons.Rounded.Add, label, modifier)
            ListItem(headlineContent = { Text(label) }, leadingContent = { Icon(Icons.Rounded.Add, contentDescription = null) }, modifier = modifier)
        }
    }
}

@Composable
private fun ServerMenu(server: RemoteServer, onEdit: (RemoteServer) -> Unit, onRemove: (RemoteServer) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(ClipIcons.MoreVert, contentDescription = stringResource(R.string.feature_network_server_menu, server.name))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MenuEntry(R.string.feature_network_edit, ClipIcons.Edit) {
                expanded = false
                onEdit(server)
            }
            MenuEntry(R.string.feature_network_remove, ClipIcons.Trash) {
                expanded = false
                onRemove(server)
            }
        }
    }
}

@Composable
private fun MenuEntry(label: Int, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)
}

@Composable
private fun Confirm(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_network_cancel)) } },
    )
}

@Composable
internal fun Notice(
    compact: Boolean,
    icon: ImageVector,
    title: String,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    if (!compact) return EmptyState(icon = icon, title = title, body = body, actionLabel = actionLabel, onAction = onAction)
    Text(
        title,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(dimensionResource(R.dimen.feature_network_list_padding)),
    )
}
