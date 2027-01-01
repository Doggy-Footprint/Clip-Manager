package com.doggy.clip_manager.feature.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.handoff.R as HandoffR
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel

private class MenuItem(@StringRes val label: Int, val run: () -> Unit)

@StringRes
internal fun favoriteLabel(favorite: Boolean): Int =
    if (favorite) R.string.feature_browser_favorite_remove else R.string.feature_browser_favorite_add

@Composable
internal fun EntryMenu(expanded: Boolean, onDismiss: () -> Unit, entry: FileEntry, actions: EntryActions, operations: OperationViewModel) {
    val source = actions.source
    val items = listOfNotNull(
        actions.onSelectRange?.let { MenuItem(R.string.feature_browser_select_range, it) },
        actions.onOpenAsFolder?.let { MenuItem(R.string.feature_browser_open_as_folder, it) },
        actions.onOpenWith?.let { MenuItem(HandoffR.string.core_handoff_open_with, it) },
        actions.onShare?.let { MenuItem(HandoffR.string.core_handoff_share, it) },
        actions.onRename?.let { MenuItem(R.string.feature_browser_rename, it) },
        actions.favorite?.let { MenuItem(favoriteLabel(it.favorite), it.toggle) },
        MenuItem(R.string.feature_browser_copy) { operations.stage(move = false, sources = listOf(source)) },
        MenuItem(R.string.feature_browser_move) { operations.stage(move = true, sources = listOf(source)) }.takeUnless { actions.readOnly },
        actions.onZip?.let { MenuItem(R.string.feature_browser_zip, it) },
        (source as? FileOperationSource.Local)?.file?.takeIf { isArchiveName(it.name) }?.let { archive ->
            MenuItem(R.string.feature_browser_extract) { operations.extract(archive) }
        },
        MenuItem(R.string.feature_browser_delete) { operations.delete(listOf(source), offerUndo = true) }.takeUnless { actions.readOnly },
        actions.onCopyPath?.let { MenuItem(R.string.feature_browser_copy_path, it) },
        MenuItem(R.string.feature_browser_info) { operations.showProperties(listOf(source)) },
    )
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        items.forEach { item ->
            DropdownMenuItem(
                text = { Text(stringResource(item.label)) },
                onClick = {
                    onDismiss()
                    item.run()
                },
            )
        }
    }
}

@Composable
internal fun EntryMenuButton(entry: FileEntry, actions: EntryActions, operations: OperationViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(ClipIcons.MoreVert, contentDescription = stringResource(R.string.feature_browser_item_menu, entry.file.name))
        }
        EntryMenu(expanded = expanded, onDismiss = { expanded = false }, entry = entry, actions = actions, operations = operations)
    }
}
