package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.operation.OperationDestination
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

internal data class ArchiveChoice(val sources: List<FileOperationSource>, val archives: List<File>)

private val FILLABLE_EXTENSIONS = setOf("zip", "cbz")

internal fun archivesBeside(sources: List<FileOperationSource>): List<File> {
    val files = sources.map { (it as? FileOperationSource.Local)?.file ?: return emptyList() }.toSet()
    val folder = files.mapTo(HashSet()) { it.parentFile }.singleOrNull() ?: return emptyList()
    return folder.listFiles { file -> file.extension.lowercase() in FILLABLE_EXTENSIONS && !file.name.startsWith(".") && file !in files && file.isFile }
        .orEmpty()
        .sortedWith(compareBy(NaturalOrder) { it.name })
}

@HiltViewModel
internal class AddToArchiveViewModel @Inject constructor() : ViewModel() {
    var choice: ArchiveChoice? by mutableStateOf(null)
        private set

    fun ask(sources: List<FileOperationSource>) {
        viewModelScope.launch { choice = ArchiveChoice(sources, withContext(Dispatchers.IO) { archivesBeside(sources) }) }
    }

    fun dismiss() {
        choice = null
    }
}

internal class AddToArchiveAction @Inject constructor() : SelectionAction, RootContent {
    override val id = "feature_browser_add_to_archive"
    override val icon = Icons.Rounded.FolderZip
    override val order = 20

    @Composable
    override fun label() = stringResource(R.string.feature_browser_add_to_archive)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = archivesBeside(sources).isNotEmpty()

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val adding: AddToArchiveViewModel = hiltViewModel()
        return adding::ask
    }

    @Composable
    override fun Content() = AddToArchiveHost(hiltViewModel(), hiltViewModel())
}

@Composable
internal fun AddToArchiveHost(adding: AddToArchiveViewModel, operations: OperationViewModel) {
    val choice = adding.choice ?: return
    ArchiveChoiceDialog(
        choice = choice,
        onChoose = { archive ->
            adding.dismiss()
            operations.addTo(archive, choice.sources)
        },
        onDismiss = adding::dismiss,
    )
}

private fun OperationViewModel.addTo(archive: File, sources: List<FileOperationSource>) {
    val waiting = staged.value
    val waitingMove = stagedMove.value
    stage(move = false, sources = sources)
    paste(OperationDestination.ArchiveDirectory(archive, path = ""))
    if (waiting.isEmpty()) cancelStage() else stage(waitingMove, waiting)
}

@Composable
internal fun ArchiveChoiceDialog(choice: ArchiveChoice, onChoose: (File) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_browser_add_to_archive_title, choice.sources.size)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(choice.archives) { archive ->
                    ListItem(
                        headlineContent = { Text(archive.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
                        leadingContent = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(role = Role.Button) { onChoose(archive) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_browser_cancel)) } },
    )
}
