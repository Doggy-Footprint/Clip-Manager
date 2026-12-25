package com.doggy.clip_manager.feature.audioplayer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.model.StorageVolume
import com.doggy.clip_manager.core.model.holding
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
internal class VoiceFolderViewModel @Inject constructor(
    private val settings: AppSettingsRepository,
    private val files: FileRepository,
) : ViewModel() {
    val chosen: StateFlow<List<String>> = settings.voiceFolders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun volumes(internalStorage: String): List<StorageVolume> =
        listOf(StorageVolume(internalStorage, files.rootDir)) + files.removableVolumes.value

    fun add(folder: File) {
        viewModelScope.launch { settings.addVoiceFolder(folder.path) }
    }

    fun remove(path: String) {
        viewModelScope.launch { settings.removeVoiceFolder(path) }
    }

    suspend fun foldersIn(folder: File): List<File> = files.list(folder)
        .filter { it.isDirectory && !it.file.name.startsWith(".") }
        .map { it.file }
        .sortedWith(compareBy(NaturalOrder) { it.name })
}

internal fun List<StorageVolume>.nameOf(folder: File): String = firstOrNull { it.root == folder }?.label ?: folder.name

internal fun List<StorageVolume>.locationOf(folder: File): String {
    val volume = holding(folder) ?: return folder.path
    return volume.label + folder.path.removePrefix(volume.root.path)
}

internal class VoiceFolderSection @Inject constructor() : SettingsSection {
    override val id = "audio-player.voice-folders"
    override val order = 100

    @Composable
    override fun title() = stringResource(R.string.feature_audio_player_voice_folders)

    @Composable
    override fun Content() = VoiceFolders(hiltViewModel())
}

@Composable
internal fun VoiceFolders(viewModel: VoiceFolderViewModel) {
    val chosen by viewModel.chosen.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    val volumes = viewModel.volumes(stringResource(R.string.feature_audio_player_internal_storage))
    Column {
        Text(
            stringResource(R.string.feature_audio_player_voice_folders_summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        chosen.forEach { path -> ChosenFolder(File(path), volumes) { viewModel.remove(path) } }
        FilledTonalButton(onClick = { adding = true }, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.feature_audio_player_voice_folders_add))
        }
    }
    if (adding) {
        FolderPicker(
            volumes = volumes,
            foldersIn = viewModel::foldersIn,
            onPick = {
                viewModel.add(it)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun ChosenFolder(folder: File, volumes: List<StorageVolume>, onRemove: () -> Unit) {
    val name = volumes.nameOf(folder)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                volumes.locationOf(folder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.feature_audio_player_voice_folders_remove, name))
        }
    }
}
