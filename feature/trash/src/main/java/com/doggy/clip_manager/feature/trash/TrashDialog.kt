package com.doggy.clip_manager.feature.trash

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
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
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("휴지통") },
        text = {
            Column {
                Text(
                    stringResource(R.string.feature_trash_retention, TRASH_RETENTION_DAYS),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (entries.isEmpty()) {
                    Text("휴지통이 비어 있습니다")
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(entries, key = { it.id }) { entry ->
                            ListItem(
                                headlineContent = { Text(entry.name) },
                                trailingContent = {
                                    TextButton(onClick = { onRestore(entry.id) }) { Text("복원") }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onEmpty) { Text("비우기") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        },
    )
}
