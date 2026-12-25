package com.doggy.clip_manager.feature.fileinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileInfoRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal data class FavoritingResult(val favorite: Boolean, val changed: Int, val leftOut: Int)

@HiltViewModel
internal class FavoritingViewModel @Inject constructor(
    private val identities: MediaIdentityRepository,
    private val fileInfo: FileInfoRepository,
) : ViewModel() {
    private val _progress = MutableStateFlow<ReadProgress?>(null)
    val progress: StateFlow<ReadProgress?> = _progress.asStateFlow()

    private val _result = MutableStateFlow<FavoritingResult?>(null)
    val result: StateFlow<FavoritingResult?> = _result.asStateFlow()

    private var job: Job? = null

    fun toggle(sources: List<FileOperationSource>) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val targets = withContext(Dispatchers.IO) { targetsOf(sources) }
            val fingerprints = identities.fingerprintsOf(targets.files.values.flatten()) { _progress.value = it }
            val favorite = !allFavorite(fingerprints.keys, targets.folders.map { it.path })
            withContext(NonCancellable) {
                for ((kind, paths) in targets.files) fileInfo.setFavorite(paths.mapNotNull { fingerprints[it] }, kind, favorite)
                for (folder in targets.folders) fileInfo.setFavoriteFolder(folder.path, favorite)
                val changed = fingerprints.size + targets.folders.size
                _result.value = FavoritingResult(favorite, changed, leftOut = sources.size - changed)
            }
            _progress.value = null
        }
    }

    private suspend fun allFavorite(paths: Collection<String>, folders: List<String>): Boolean {
        val infos = fileInfo.observeByPath().first()
        return paths.all { infos[it]?.favorite == true } && fileInfo.observeFavoriteFolders().first().containsAll(folders)
    }

    fun cancel() {
        job?.cancel()
        _progress.value = null
    }

    fun consumeResult() {
        _result.value = null
    }
}
