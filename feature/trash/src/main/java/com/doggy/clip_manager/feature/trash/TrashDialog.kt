package com.doggy.clip_manager.feature.trash

import android.os.Environment
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.doggy.clip_manager.core.data.operation.TRASH_RETENTION_DAYS
import com.doggy.clip_manager.core.data.operation.TrashEntry
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

internal class TrashRailAction @Inject constructor() : RailAction {
    override val id = "sidelayer.trash"
    override val icon: ImageVector = ClipIcons.Trash
    override val order = 0

    @Composable
    override fun label() = stringResource(R.string.feature_trash_trash)

    @Composable
    override fun rememberOnClick(): () -> Unit {
        val operations: OperationViewModel = hiltViewModel()
        return remember(operations) { operations::openTrash }
    }
}

internal class TrashRootContent @Inject constructor() : RootContent {
    @Composable
    override fun Content() = TrashDialogHost(hiltViewModel())
}

@Module
@InstallIn(SingletonComponent::class)
internal interface TrashModule {
    @Binds
    @IntoSet
    fun railAction(action: TrashRailAction): RailAction

    @Binds
    @IntoSet
    fun dialog(content: TrashRootContent): RootContent
}

@Composable
internal fun TrashDialogHost(
    operations: OperationViewModel,
    choice: TrashChoiceViewModel = viewModel { TrashChoiceViewModel() },
) {
    val showTrash by operations.showTrash.collectAsStateWithLifecycle()
    LaunchedEffect(showTrash) { if (!showTrash) choice.clear() }
    if (!showTrash) return
    val entries by operations.trashEntries.collectAsStateWithLifecycle()
    val chosen by choice.ids.collectAsStateWithLifecycle()
    val busy by operations.busy.collectAsStateWithLifecycle()
    TrashDialog(
        entries = entries,
        chosen = chosen,
        busy = busy,
        onChoose = choice::choose,
        onRestore = operations::restore,
        onDeleteForever = operations::deleteForever,
        onEmpty = operations::emptyTrash,
        onDismiss = operations::closeTrash,
    )
}

private enum class Removal { CHOSEN, EVERYTHING }

@Composable
internal fun TrashDialog(
    entries: List<TrashEntry>,
    chosen: Set<String>,
    busy: Boolean,
    onChoose: (Set<String>) -> Unit,
    onRestore: (List<String>) -> Unit,
    onDeleteForever: (List<String>) -> Unit,
    onEmpty: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    now: Long = System.currentTimeMillis(),
) {
    val chosenIds = remember(entries, chosen) { entries.map { it.id }.filter { it in chosen } }
    val listState = rememberLazyListState()
    var confirming by rememberSaveable { mutableStateOf<Removal?>(null) }
    val removedCount = when (confirming) {
        Removal.CHOSEN -> chosenIds.size
        Removal.EVERYTHING -> entries.size
        null -> 0
    }
    val choose = { ids: Set<String> ->
        confirming = null
        onChoose(ids)
    }
    if (removedCount > 0) {
        val everything = confirming == Removal.EVERYTHING
        RemovalDialog(
            title = stringResource(if (everything) R.string.feature_trash_empty_title else R.string.feature_trash_delete_title),
            action = stringResource(if (everything) R.string.feature_trash_empty else R.string.feature_trash_delete),
            count = removedCount,
            enabled = !busy,
            onConfirm = {
                choose(emptySet())
                if (everything) onEmpty(entries.map { it.id }) else onDeleteForever(chosenIds)
            },
            onDismiss = { confirming = null },
        )
        return
    }
    val canAct = chosenIds.isNotEmpty() && !busy
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.feature_trash_trash), Modifier.weight(1f))
                if (entries.isNotEmpty()) {
                    val allChosen = chosenIds.size == entries.size
                    TextButton(
                        onClick = { choose(if (allChosen) emptySet() else entries.mapTo(mutableSetOf()) { it.id }) },
                        enabled = !busy,
                    ) {
                        Text(stringResource(if (allChosen) R.string.feature_trash_choose_none else R.string.feature_trash_choose_all))
                    }
                }
            }
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.feature_trash_retention, TRASH_RETENTION_DAYS),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (entries.isEmpty()) {
                    Text(stringResource(R.string.feature_trash_nothing))
                } else {
                    LazyColumn(Modifier.fillMaxWidth(), listState) {
                        items(entries, key = { it.id }) { entry ->
                            TrashRow(entry, now, picked = entry.id in chosen, enabled = !busy) { picked ->
                                choose(if (picked) chosen + entry.id else chosen - entry.id)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FlowRow {
                DestructiveButton(stringResource(R.string.feature_trash_delete_count, chosenIds.size), enabled = canAct) {
                    confirming = Removal.CHOSEN
                }
                TextButton(
                    onClick = {
                        choose(emptySet())
                        onRestore(chosenIds)
                    },
                    enabled = canAct,
                ) {
                    Text(stringResource(R.string.feature_trash_restore, chosenIds.size))
                }
            }
        },
        dismissButton = {
            FlowRow {
                DestructiveButton(stringResource(R.string.feature_trash_empty), enabled = entries.isNotEmpty() && !busy) {
                    confirming = Removal.EVERYTHING
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_trash_close)) }
            }
        },
    )
}

@Composable
private fun TrashRow(entry: TrashEntry, now: Long, picked: Boolean, enabled: Boolean, onPick: (Boolean) -> Unit) {
    val place = when {
        entry.archiveOrigin != null -> File(entry.archiveOrigin).name
        File(entry.originalParent) == Environment.getExternalStorageDirectory() -> stringResource(R.string.feature_trash_internal_storage)
        else -> File(entry.originalParent).name
    }
    val daysLeft = (TRASH_RETENTION_DAYS - TimeUnit.MILLISECONDS.toDays(now - entry.deletedAtMillis)).coerceAtLeast(0).toInt()
    val left = if (daysLeft == 0) stringResource(R.string.feature_trash_today) else stringResource(R.string.feature_trash_days_left, daysLeft)
    val size = entry.sizeBytes?.let { Formatter.formatShortFileSize(LocalContext.current, it) }
    ListItem(
        headlineContent = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                if (size == null) {
                    stringResource(R.string.feature_trash_details, place, left)
                } else {
                    stringResource(R.string.feature_trash_details_with_size, place, size, left)
                },
            )
        },
        leadingContent = { Checkbox(checked = picked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier.toggleable(value = picked, enabled = enabled, role = Role.Checkbox, onValueChange = onPick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun RemovalDialog(title: String, action: String, count: Int, enabled: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(stringResource(R.string.feature_trash_removal_body, count)) },
        confirmButton = { DestructiveButton(action, enabled, onConfirm) },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_trash_cancel)) } },
    )
}

@Composable
private fun DestructiveButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Text(label) }
}
