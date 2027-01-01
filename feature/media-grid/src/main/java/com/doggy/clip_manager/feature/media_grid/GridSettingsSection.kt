package com.doggy.clip_manager.feature.media_grid

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
internal class GridSettingsViewModel @Inject constructor(
    private val media: MediaRepository,
    private val files: FileRepository,
    private val store: MediaGridSettingsStore,
) : ViewModel() {
    val settings: StateFlow<MediaGridSettings> =
        store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MediaGridSettings())

    fun showOnCards(parts: CardParts) {
        viewModelScope.launch { store.update { it.copy(card = parts) } }
    }

    fun chooseFolders(kind: MediaKind, folders: Set<String>) {
        viewModelScope.launch { store.update { it.copy(folders = it.folders + (kind to folders)) } }
    }

    suspend fun foldersWith(kind: MediaKind, chosen: Set<String>): List<MediaFolder> = withContext(Dispatchers.Default) {
        val entries = media.query(MediaQuery(setOf(kind)))
        val volumes = listOf(files.rootDir) + files.removableVolumes.value.map { it.root }
        foldersHolding(entries, volumes, chosen)
    }

    fun nameOf(folder: String): String =
        files.removableVolumes.value.firstOrNull { it.root == File(folder) }?.label ?: folder.substringAfterLast('/')

    fun isInternalStorage(folder: String): Boolean = files.rootDir == File(folder)
}

internal class GridSettingsSection @Inject constructor() : SettingsSection {
    override val id = "media-grid.list"
    override val order = 100

    @Composable
    override fun title() = stringResource(R.string.feature_media_grid_settings_title)

    @Composable
    override fun Content() = GridSettings(hiltViewModel())
}

@Composable
internal fun GridSettings(viewModel: GridSettingsViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val spacing = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_dialog_spacing))
    Column(verticalArrangement = spacing) {
        Text(stringResource(R.string.feature_media_grid_settings_card), style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = spacing) {
            val card = settings.card
            PartChip(R.string.feature_media_grid_settings_thumbnail, card.thumbnail) { viewModel.showOnCards(card.copy(thumbnail = it)) }
            PartChip(R.string.feature_media_grid_settings_name, card.name) { viewModel.showOnCards(card.copy(name = it)) }
            PartChip(R.string.feature_media_grid_sort_size, card.size) { viewModel.showOnCards(card.copy(size = it)) }
        }
        ChosenFolders(R.string.feature_media_grid_settings_video_folders, MediaKind.VIDEO, settings, viewModel)
        ChosenFolders(R.string.feature_media_grid_settings_audio_folders, MediaKind.AUDIO, settings, viewModel)
        ChosenFolders(R.string.feature_media_grid_settings_image_folders, MediaKind.IMAGE, settings, viewModel)
    }
}

@Composable
private fun PartChip(@StringRes label: Int, shown: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(selected = shown, onClick = { onChange(!shown) }, label = { Text(stringResource(label)) })
}

@Composable
private fun ChosenFolders(@StringRes title: Int, kind: MediaKind, settings: MediaGridSettings, viewModel: GridSettingsViewModel) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val chosen = settings.foldersOf(kind)
    val all = stringResource(R.string.feature_media_grid_folders_all)
    val names = chosen.map { folderName(viewModel, it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                names.joinToString(", ").ifEmpty { all },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.feature_media_grid_folders_choose)) }
    }
    if (choosing) {
        FolderDialog(
            title = title,
            chosen = chosen,
            load = { viewModel.foldersWith(kind, chosen) },
            nameOf = { folderName(viewModel, it) },
            onConfirm = {
                viewModel.chooseFolders(kind, it)
                choosing = false
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
private fun folderName(viewModel: GridSettingsViewModel, folder: String): String =
    if (viewModel.isInternalStorage(folder)) stringResource(R.string.feature_media_grid_internal_storage) else viewModel.nameOf(folder)

@Composable
internal fun FolderDialog(
    @StringRes title: Int,
    chosen: Set<String>,
    load: suspend () -> List<MediaFolder>,
    nameOf: @Composable (String) -> String,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(chosen.toList()) }
    val folders by produceState<List<MediaFolder>?>(null) { value = load() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column {
                Text(stringResource(R.string.feature_media_grid_folders_hint), style = MaterialTheme.typography.bodyMedium)
                when (val shown = folders) {
                    null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    else -> LazyColumn {
                        item { FolderRow(stringResource(R.string.feature_media_grid_folders_all), 0, null, picked.isEmpty()) { picked = emptyList() } }
                        items(shown, key = { it.path }) { folder ->
                            FolderRow(nameOf(folder.path), folder.depth, folder.files, folder.path in picked) { on ->
                                picked = if (on) picked + folder.path else picked - folder.path
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked.toSet()) }) { Text(stringResource(R.string.feature_media_grid_folders_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_media_grid_zip_cancel)) } },
    )
}

@Composable
private fun FolderRow(name: String, depth: Int, files: Int?, picked: Boolean, onPick: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.feature_media_grid_touch_target))
            .toggleable(value = picked, role = Role.Checkbox, onValueChange = onPick)
            .padding(start = dimensionResource(R.dimen.feature_media_grid_folder_indent) * depth),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.feature_media_grid_dialog_spacing)),
    ) {
        Checkbox(checked = picked, onCheckedChange = null)
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (files != null) Text("$files", style = MaterialTheme.typography.labelMedium)
    }
}
