package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.FileEntry
import com.doggy.clip_manager.core.operation.ItemActionsMenu
import com.doggy.clip_manager.core.operation.OperationViewModel
import java.io.File

@Composable
internal fun EntryMenu(expanded: Boolean, onDismiss: () -> Unit, entry: FileEntry, actions: EntryActions, operations: OperationViewModel) {
    val source = actions.source
    ItemActionsMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        onCopy = { operations.toggle(source); operations.stage(move = false) },
        onMove = { operations.toggle(source); operations.stage(move = true) },
        onZip = { operations.zip(listOf(source), File(entry.file.parentFile, "archive_${System.currentTimeMillis()}.zip")) },
        onDelete = { operations.delete(listOf(source), offerUndo = true) },
        onInfo = { operations.showProperties(listOf(source)) },
        onOpenAsFolder = actions.onOpenAsFolder,
        onRename = actions.onRename,
    )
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
