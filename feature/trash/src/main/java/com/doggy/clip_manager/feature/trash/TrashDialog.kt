package com.doggy.clip_manager.feature.trash

import android.os.Environment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

internal class TrashDialogHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val operations: OperationViewModel = hiltViewModel()
        val showTrash by operations.showTrash.collectAsStateWithLifecycle()
        val trashEntries by operations.trashEntries.collectAsStateWithLifecycle()
        if (showTrash) {
            TrashDialog(
                entries = trashEntries,
                onRestore = operations::restore,
                onEmpty = operations::emptyTrash,
                onDismiss = operations::closeTrash,
            )
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface TrashModule {
    @Binds
    @IntoSet
    fun railAction(action: TrashRailAction): RailAction

    @Binds
    @IntoSet
    fun dialog(host: TrashDialogHost): RootContent
}

@Composable
fun TrashDialog(
    entries: List<TrashEntry>,
    onRestore: (String) -> Unit,
    onEmpty: () -> Unit,
    onDismiss: () -> Unit,
    now: Long = System.currentTimeMillis(),
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    if (confirming && entries.isNotEmpty()) {
        EmptyTrashDialog(
            count = entries.size,
            onConfirm = {
                confirming = false
                onEmpty()
            },
            onDismiss = { confirming = false },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_trash_trash)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.feature_trash_retention, TRASH_RETENTION_DAYS),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (entries.isEmpty()) {
                    Text(stringResource(R.string.feature_trash_nothing))
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(entries, key = { it.id }) { TrashRow(it, now, onRestore) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_trash_close)) } },
        dismissButton = {
            TextButton(
                onClick = { confirming = true },
                enabled = entries.isNotEmpty(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.feature_trash_empty)) }
        },
    )
}

@Composable
private fun TrashRow(entry: TrashEntry, now: Long, onRestore: (String) -> Unit) {
    val place = when {
        entry.archiveOrigin != null -> File(entry.archiveOrigin).name
        File(entry.originalParent) == Environment.getExternalStorageDirectory() -> stringResource(R.string.feature_trash_internal_storage)
        else -> File(entry.originalParent).name
    }
    val daysLeft = (TRASH_RETENTION_DAYS - TimeUnit.MILLISECONDS.toDays(now - entry.deletedAtMillis)).coerceAtLeast(0).toInt()
    val left = if (daysLeft == 0) stringResource(R.string.feature_trash_today) else stringResource(R.string.feature_trash_days_left, daysLeft)
    ListItem(
        headlineContent = { Text(entry.name, maxLines = 2, overflow = TextOverflow.MiddleEllipsis) },
        supportingContent = { Text(stringResource(R.string.feature_trash_details, place, left)) },
        trailingContent = { TextButton(onClick = { onRestore(entry.id) }) { Text(stringResource(R.string.feature_trash_restore)) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun EmptyTrashDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_trash_empty_title)) },
        text = { Text(stringResource(R.string.feature_trash_empty_body, count)) },
        confirmButton = {
            TextButton(onClick = onConfirm, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(R.string.feature_trash_empty))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_trash_cancel)) } },
    )
}
